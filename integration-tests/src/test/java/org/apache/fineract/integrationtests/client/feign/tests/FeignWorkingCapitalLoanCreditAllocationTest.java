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
package org.apache.fineract.integrationtests.client.feign.tests;

import static org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder.principalOnlyChargebackRule;
import static org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder.ruleBasedChargebackRule;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.EnumOptionData;
import org.apache.fineract.client.models.GetWorkingCapitalCreditAllocation;
import org.apache.fineract.client.models.GetWorkingCapitalLoanProductsTemplateResponse;
import org.apache.fineract.client.models.GetWorkingCapitalLoanTransactionIdResponse;
import org.apache.fineract.client.models.PostWorkingCapitalCreditAllocation;
import org.apache.fineract.client.models.PutWorkingCapitalLoanProductsProductIdRequest;
import org.apache.fineract.client.models.PutWorkingCapitalLoansLoanIdRequest;
import org.apache.fineract.client.models.WorkingCapitalCreditAllocationOrder;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignWorkingCapitalLoanHelper;
import org.apache.fineract.integrationtests.client.feign.modules.WorkingCapitalLoanRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductHelper;
import org.apache.fineract.integrationtests.common.workingcapitalloanproduct.WorkingCapitalLoanProductTestBuilder;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Chargeback credit allocation rules of working capital loan products and loans: configuration on the product, the
 * template options, the copy to the loan at application, the loan level override, and the strategy the chargeback reads
 * from the loan.
 */
public class FeignWorkingCapitalLoanCreditAllocationTest extends FeignIntegrationTest {

    private static final String DATE = "01 January 2026";
    private static final String[] PENALTY_FEE_PRINCIPAL = { "PENALTY", "FEE", "PRINCIPAL" };
    private static final String[] PRINCIPAL_FEE_PENALTY = { "PRINCIPAL", "FEE", "PENALTY" };

    private FeignWorkingCapitalLoanHelper wcLoanHelper;
    private FeignClientHelper clientHelper;
    private FeignBusinessDateHelper businessDateHelper;
    private WorkingCapitalLoanProductHelper productHelper;

    private final List<Long> createdLoanIds = new ArrayList<>();

    @BeforeAll
    void setupCreditAllocationHelpers() {
        wcLoanHelper = new FeignWorkingCapitalLoanHelper(fineractClient());
        clientHelper = new FeignClientHelper(fineractClient());
        businessDateHelper = new FeignBusinessDateHelper(fineractClient());
        productHelper = new WorkingCapitalLoanProductHelper();
    }

    @AfterAll
    void cleanupEntities() {
        createdLoanIds.forEach(wcLoanHelper::cleanupLoan);
        createdLoanIds.clear();
    }

    @Test
    void productWithoutRuleHasNoCreditAllocation() {
        final Long productId = createProduct(null);
        assertNull(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation());
    }

    @Test
    void productWithPrincipalOnlyRuleReadsBackTheSame() {
        final Long productId = createProduct(List.of(principalOnlyChargebackRule()));
        assertPrincipalOnly(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation());
    }

    @Test
    void productWithRuleBasedRuleReadsBackTheSameOrder() {
        final Long productId = createProduct(List.of(ruleBasedChargebackRule(PRINCIPAL_FEE_PENALTY)));
        assertRuleBased(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation(), PRINCIPAL_FEE_PENALTY);
    }

    @Test
    void productUpdateReplacesAndRemovesTheRule() {
        final Long productId = createProduct(null);

        productHelper.updateWorkingCapitalLoanProductById(productId, new PutWorkingCapitalLoanProductsProductIdRequest()
                .creditAllocation(List.of(ruleBasedChargebackRule(PENALTY_FEE_PRINCIPAL))));
        assertRuleBased(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation(), PENALTY_FEE_PRINCIPAL);

        productHelper.updateWorkingCapitalLoanProductById(productId,
                new PutWorkingCapitalLoanProductsProductIdRequest().creditAllocation(List.of(principalOnlyChargebackRule())));
        assertPrincipalOnly(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation());

        // An update that does not send creditAllocation keeps the rule.
        productHelper.updateWorkingCapitalLoanProductById(productId,
                new PutWorkingCapitalLoanProductsProductIdRequest().description("credit allocation kept"));
        assertPrincipalOnly(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation());

        productHelper.updateWorkingCapitalLoanProductById(productId,
                new PutWorkingCapitalLoanProductsProductIdRequest().creditAllocation(List.of()));
        assertNull(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation());
    }

    @Test
    void invalidProductRulesAreRejected() {
        assertProductRejected(
                List.of(new PostWorkingCapitalCreditAllocation().transactionType("REPAYMENT").creditAllocationStrategy("PRINCIPAL_ONLY")),
                "wc-credit-allocation.with.not.valid.transaction.type");
        assertProductRejected(List.of(principalOnlyChargebackRule(), ruleBasedChargebackRule(PENALTY_FEE_PRINCIPAL)),
                "wc-credit-allocation.with.duplicate.transaction.type");
        assertProductRejected(List.of(ruleBasedChargebackRule("PENALTY", "FEE", "PRINCIPAL", "INTEREST")),
                "wc-credit-allocation.interest.not.supported");
        assertProductRejected(List.of(ruleBasedChargebackRule("PENALTY", "FEE")), "wc-credit-allocation-order.must.contain.3.entries");
        assertProductRejected(List.of(ruleBasedChargebackRule("PENALTY", "FEE", "FEE")),
                "wc-credit-allocation.must.not.have.duplicate.allocation.rule");
        assertProductRejected(
                List.of(principalOnlyChargebackRule()
                        .creditAllocationOrder(ruleBasedChargebackRule(PENALTY_FEE_PRINCIPAL).getCreditAllocationOrder())),
                "wc-credit-allocation.credit_allocation_order.must.not.be.provided.for.strategy");
        assertProductRejected(
                List.of(new PostWorkingCapitalCreditAllocation().transactionType("CHARGEBACK").creditAllocationStrategy("RULE_BASED")),
                "wc-credit-allocation.rule_based.must.contain.credit_allocation_order");
        assertProductRejected(
                List.of(new PostWorkingCapitalCreditAllocation().transactionType("CHARGEBACK").creditAllocationStrategy("RULE_BASED")
                        .creditAllocationOrder(List.of(new WorkingCapitalCreditAllocationOrder().creditAllocationRule("PENALTY").order(1),
                                new WorkingCapitalCreditAllocationOrder().creditAllocationRule("FEE").order(2),
                                new WorkingCapitalCreditAllocationOrder().creditAllocationRule("PRINCIPAL").order(4)))),
                "wc-credit-allocation.invalid.order");

        final Long productId = createProduct(List.of(principalOnlyChargebackRule()));
        final CallFailedRuntimeException updateFailure = productHelper.updateWorkingCapitalLoanProductByIdExpectingFailure(productId,
                new PutWorkingCapitalLoanProductsProductIdRequest().creditAllocation(List.of(ruleBasedChargebackRule("PENALTY", "FEE"))));
        assertFailure(updateFailure, 400, "wc-credit-allocation-order.must.contain.3.entries");
        assertPrincipalOnly(productHelper.retrieveWorkingCapitalLoanProductById(productId).getCreditAllocation());
    }

    @Test
    void templateListsTheCreditAllocationOptions() {
        final GetWorkingCapitalLoanProductsTemplateResponse template = productHelper.retrieveTemplate();
        assertEquals(List.of("CHARGEBACK"), codes(template.getCreditAllocationTransactionTypes()));
        assertEquals(List.of("PENALTY", "FEE", "PRINCIPAL"), codes(template.getCreditAllocationAllocationTypes()));
        assertEquals(List.of("RULE_BASED", "PRINCIPAL_ONLY"), codes(template.getCreditAllocationStrategyOptions()));
    }

    @Test
    void loanCopiesTheProductRuleAndKeepsItWhenTheProductChanges() {
        final Long productId = createProduct(List.of(ruleBasedChargebackRule(PENALTY_FEE_PRINCIPAL)));
        final Long loanId = submit(productId, null);
        assertRuleBased(wcLoanHelper.getLoanDetails(loanId).getCreditAllocation(), PENALTY_FEE_PRINCIPAL);

        productHelper.updateWorkingCapitalLoanProductById(productId,
                new PutWorkingCapitalLoanProductsProductIdRequest().creditAllocation(List.of(principalOnlyChargebackRule())));

        assertRuleBased(wcLoanHelper.getLoanDetails(loanId).getCreditAllocation(), PENALTY_FEE_PRINCIPAL);
        assertPrincipalOnly(wcLoanHelper.getLoanDetails(submit(productId, null)).getCreditAllocation());
    }

    @Test
    void loanOverrideReplacesTheProductRule() {
        final Long productId = createProduct(List.of(ruleBasedChargebackRule(PENALTY_FEE_PRINCIPAL)));

        assertPrincipalOnly(wcLoanHelper.getLoanDetails(submit(productId, List.of(principalOnlyChargebackRule()))).getCreditAllocation());
        assertNull(wcLoanHelper.getLoanDetails(submit(productId, List.of())).getCreditAllocation());

        final Long loanId = submit(productId, null);
        wcLoanHelper.modifyApplication(loanId, new PutWorkingCapitalLoansLoanIdRequest()
                .creditAllocation(List.of(ruleBasedChargebackRule(PRINCIPAL_FEE_PENALTY))).locale("en").dateFormat("dd MMMM yyyy"));
        assertRuleBased(wcLoanHelper.getLoanDetails(loanId).getCreditAllocation(), PRINCIPAL_FEE_PENALTY);

        final CallFailedRuntimeException submitFailure = wcLoanHelper.submitApplicationExpectingFailure(WorkingCapitalLoanRequestBuilders
                .submitApplication(clientHelper.createClient(DATE), productId, BigDecimal.valueOf(1000), BigDecimal.valueOf(18), DATE, DATE)
                .creditAllocation(List.of(ruleBasedChargebackRule("PENALTY", "INTEREST", "FEE"))));
        assertFailure(submitFailure, 400, "wc-credit-allocation.interest.not.supported");
        final CallFailedRuntimeException modifyFailure = wcLoanHelper.modifyApplicationExpectingFailure(loanId,
                new PutWorkingCapitalLoansLoanIdRequest()
                        .creditAllocation(List.of(principalOnlyChargebackRule(), principalOnlyChargebackRule())).locale("en")
                        .dateFormat("dd MMMM yyyy"));
        assertFailure(modifyFailure, 400, "wc-credit-allocation.with.duplicate.transaction.type");
        assertRuleBased(wcLoanHelper.getLoanDetails(loanId).getCreditAllocation(), PRINCIPAL_FEE_PENALTY);
    }

    @Test
    void chargebackFollowsTheStrategyOfTheLoan() {
        businessDateHelper.runAt("2026-01-01", () -> {
            final Long productId = createProduct(List.of(ruleBasedChargebackRule(PENALTY_FEE_PRINCIPAL)));
            final Long principalOnlyLoanId = disburse(submit(productId, List.of(principalOnlyChargebackRule())));
            final Long noRuleLoanId = disburse(submit(productId, List.of()));
            final Long ruleBasedLoanId = disburse(submit(productId, null));

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-10");
            final Long principalOnlyRepaymentId = repay(principalOnlyLoanId);
            final Long noRuleRepaymentId = repay(noRuleLoanId);
            final Long ruleBasedRepaymentId = repay(ruleBasedLoanId);

            businessDateHelper.updateBusinessDate("BUSINESS_DATE", "2026-01-15");
            final BigDecimal amount = BigDecimal.valueOf(100);
            wcLoanHelper.chargeback(principalOnlyLoanId, principalOnlyRepaymentId, WorkingCapitalLoanRequestBuilders.chargeback(amount));
            wcLoanHelper.chargeback(noRuleLoanId, noRuleRepaymentId, WorkingCapitalLoanRequestBuilders.chargeback(amount));
            FeignWorkingCapitalLoanHelper.assertEqualBigDecimal(amount,
                    wcLoanHelper.getLoanDetails(principalOnlyLoanId).getBalance().getPrincipalChargedBack(), "principal only");
            FeignWorkingCapitalLoanHelper.assertEqualBigDecimal(amount,
                    wcLoanHelper.getLoanDetails(noRuleLoanId).getBalance().getPrincipalChargedBack(), "no rule");

            // The rule based split is not available yet.
            final CallFailedRuntimeException failure = wcLoanHelper.chargebackExpectingFailure(ruleBasedLoanId, ruleBasedRepaymentId,
                    WorkingCapitalLoanRequestBuilders.chargeback(amount));
            assertFailure(failure, 403, "error.msg.wc.loan.chargeback.credit.allocation.strategy.not.supported");
        });
    }

    private Long createProduct(final List<PostWorkingCapitalCreditAllocation> creditAllocation) {
        return productHelper
                .createWorkingCapitalLoanProduct(
                        new WorkingCapitalLoanProductTestBuilder().withName("WCL CA " + Utils.uniqueRandomStringGenerator("", 8))
                                .withShortName(Utils.uniqueRandomStringGenerator("", 4)).withCreditAllocation(creditAllocation).build())
                .getResourceId();
    }

    private void assertProductRejected(final List<PostWorkingCapitalCreditAllocation> creditAllocation, final String errorCode) {
        final CallFailedRuntimeException failure = productHelper.createWorkingCapitalLoanProductExpectingFailure(
                new WorkingCapitalLoanProductTestBuilder().withName("WCL CA " + Utils.uniqueRandomStringGenerator("", 8))
                        .withShortName(Utils.uniqueRandomStringGenerator("", 4)).withCreditAllocation(creditAllocation).build());
        assertFailure(failure, 400, errorCode);
    }

    private Long submit(final Long productId, final List<PostWorkingCapitalCreditAllocation> creditAllocation) {
        final Long clientId = clientHelper.createClient(DATE);
        final Long loanId = wcLoanHelper.submitApplication(WorkingCapitalLoanRequestBuilders
                .submitApplication(clientId, productId, BigDecimal.valueOf(1000), BigDecimal.valueOf(18), DATE, DATE)
                .creditAllocation(creditAllocation));
        createdLoanIds.add(loanId);
        return loanId;
    }

    private Long disburse(final Long loanId) {
        wcLoanHelper.approve(loanId, WorkingCapitalLoanRequestBuilders.approve(DATE, BigDecimal.valueOf(1000), DATE));
        wcLoanHelper.disburse(loanId, WorkingCapitalLoanRequestBuilders.disburse(DATE, BigDecimal.valueOf(1000)));
        return loanId;
    }

    private Long repay(final Long loanId) {
        wcLoanHelper.makeRepayment(loanId, WorkingCapitalLoanRequestBuilders.repayment(BigDecimal.valueOf(400), "10 January 2026"));
        return wcLoanHelper.getTransactions(loanId).stream().filter(txn -> txn.getType() != null)
                .filter(txn -> Boolean.TRUE.equals(txn.getType().getRepayment())).map(GetWorkingCapitalLoanTransactionIdResponse::getId)
                .findFirst().orElseThrow(() -> new AssertionError("Repayment not found on loan " + loanId));
    }

    private static void assertPrincipalOnly(final List<GetWorkingCapitalCreditAllocation> creditAllocation) {
        assertNotNull(creditAllocation, "credit allocation should be present");
        assertEquals(1, creditAllocation.size(), "one credit allocation rule");
        final GetWorkingCapitalCreditAllocation rule = creditAllocation.getFirst();
        assertEquals("CHARGEBACK", rule.getTransactionType());
        assertEquals("PRINCIPAL_ONLY", rule.getCreditAllocationStrategy());
        assertTrue(rule.getCreditAllocationOrder() == null || rule.getCreditAllocationOrder().isEmpty(), "no allocation order");
    }

    private static void assertRuleBased(final List<GetWorkingCapitalCreditAllocation> creditAllocation, final String... expectedOrder) {
        assertNotNull(creditAllocation, "credit allocation should be present");
        assertEquals(1, creditAllocation.size(), "one credit allocation rule");
        final GetWorkingCapitalCreditAllocation rule = creditAllocation.getFirst();
        assertEquals("CHARGEBACK", rule.getTransactionType());
        assertEquals("RULE_BASED", rule.getCreditAllocationStrategy());
        assertNotNull(rule.getCreditAllocationOrder(), "allocation order should be present");
        assertEquals(List.of(expectedOrder),
                rule.getCreditAllocationOrder().stream().map(WorkingCapitalCreditAllocationOrder::getCreditAllocationRule).toList());
        assertEquals(List.of(1, 2, 3),
                rule.getCreditAllocationOrder().stream().map(WorkingCapitalCreditAllocationOrder::getOrder).toList());
    }

    private static void assertFailure(final CallFailedRuntimeException failure, final int status, final String errorCode) {
        assertEquals(status, failure.getStatus(), failure.getResponseBody());
        assertTrue(failure.getResponseBody().contains(errorCode), failure.getResponseBody());
    }

    private static List<String> codes(final List<EnumOptionData> options) {
        assertNotNull(options, "options should be present");
        return options.stream().map(EnumOptionData::getCode).toList();
    }
}
