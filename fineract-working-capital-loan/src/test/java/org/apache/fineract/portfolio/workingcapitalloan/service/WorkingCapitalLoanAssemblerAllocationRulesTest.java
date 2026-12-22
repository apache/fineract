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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.PaymentAllocationTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPaymentAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanCreditAllocationMapper;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanPaymentAllocationMapper;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalCreditAllocationsJsonParser;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalCreditAllocationsValidator;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProduct;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductPaymentAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetail;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalPaymentAllocationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.repository.WorkingCapitalLoanProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The {@code creditAllocation} and {@code paymentAllocation} parameters on a loan modify. An array replaces the loan
 * rules. Null or no value keeps them, and the product rules are not copied again. An empty {@code creditAllocation}
 * array removes the credit allocation rules. When the product changes, the loan takes a copy of the rules of the new
 * product, unless the request gives rules of its own. The loan also takes the chargeback settings of the new product.
 */
@ExtendWith(MockitoExtension.class)
class WorkingCapitalLoanAssemblerAllocationRulesTest {

    @Spy
    private FromJsonHelper fromApiJsonHelper;

    @Spy
    private WorkingCapitalCreditAllocationsJsonParser creditAllocationParser = new WorkingCapitalCreditAllocationsJsonParser(
            new WorkingCapitalCreditAllocationsValidator());

    @Mock
    private WorkingCapitalLoanCreditAllocationMapper workingCapitalLoanCreditAllocationMapper;

    @Mock
    private WorkingCapitalLoanPaymentAllocationMapper workingCapitalLoanPaymentAllocationMapper;

    @Mock
    private WorkingCapitalLoanProductRepository loanProductRepository;

    @Mock
    private WorkingCapitalLoanProduct product;

    @Mock
    private WorkingCapitalLoanProduct otherProduct;

    @InjectMocks
    private WorkingCapitalLoanAssemblerImpl assembler;

    private WorkingCapitalLoan loan;

    @BeforeEach
    void createLoanWithRuleBasedRule() {
        loan = new WorkingCapitalLoan();
        loan.setLoanProduct(product);
        loan.getCreditAllocationRules().add(new WorkingCapitalLoanCreditAllocationRule(loan, CreditAllocationTransactionType.CHARGEBACK,
                CreditAllocationStrategy.RULE_BASED, List.of(AllocationType.PENALTY, AllocationType.FEE, AllocationType.PRINCIPAL)));
        loan.getPaymentAllocationRules().add(new WorkingCapitalLoanPaymentAllocationRule(loan, PaymentAllocationTransactionType.DEFAULT,
                List.of(WorkingCapitalPaymentAllocationType.values())));
    }

    @Test
    void updateFrom_nullPaymentAllocation_keepsTheLoanRules() {
        final Map<String, Object> changes = assembler.updateFrom(command("{\"paymentAllocation\": null}"), loan);

        assertPaymentAllocationRuleKept();
        assertThat(changes).doesNotContainKey(WorkingCapitalLoanProductConstants.paymentAllocationParamName);
    }

    @Test
    void updateFrom_noPaymentAllocation_keepsTheLoanRules() {
        final Map<String, Object> changes = assembler.updateFrom(command("{}"), loan);

        assertPaymentAllocationRuleKept();
        assertThat(changes).doesNotContainKey(WorkingCapitalLoanProductConstants.paymentAllocationParamName);
    }

    @Test
    void updateFrom_nullCreditAllocation_keepsTheLoanRules() {
        final Map<String, Object> changes = assembler.updateFrom(command("{\"creditAllocation\": null}"), loan);

        assertRuleBasedRuleKept();
        assertThat(changes).doesNotContainKey(WorkingCapitalLoanProductConstants.creditAllocationParamName);
    }

    @Test
    void updateFrom_noCreditAllocation_keepsTheLoanRules() {
        final Map<String, Object> changes = assembler.updateFrom(command("{}"), loan);

        assertRuleBasedRuleKept();
        assertThat(changes).doesNotContainKey(WorkingCapitalLoanProductConstants.creditAllocationParamName);
        verify(creditAllocationParser, never()).assembleCreditAllocationRules(any());
    }

    @Test
    void updateFrom_emptyCreditAllocation_removesTheLoanRules() {
        final Map<String, Object> changes = assembler.updateFrom(command("{\"creditAllocation\": []}"), loan);

        assertThat(loan.getCreditAllocationRules()).isEmpty();
        assertThat(changes).containsKey(WorkingCapitalLoanProductConstants.creditAllocationParamName);
    }

    @Test
    void updateFrom_principalOnlyCreditAllocation_replacesTheLoanRule() {
        final Map<String, Object> changes = assembler.updateFrom(command(
                "{\"creditAllocation\": [{\"transactionType\": \"CHARGEBACK\", \"creditAllocationStrategy\": \"PRINCIPAL_ONLY\"}]}"), loan);

        assertThat(loan.getCreditAllocationRules()).singleElement().satisfies(rule -> {
            assertThat(rule.getTransactionType()).isEqualTo(CreditAllocationTransactionType.CHARGEBACK);
            assertThat(rule.getAllocationStrategy()).isEqualTo(CreditAllocationStrategy.PRINCIPAL_ONLY);
            assertThat(rule.getAllocationTypes()).isEmpty();
        });
        assertThat(changes).containsKey(WorkingCapitalLoanProductConstants.creditAllocationParamName);
    }

    @Test
    void updateFrom_productChangeWithoutRules_copiesTheRulesOfTheNewProduct() {
        givenOtherProductWithPrincipalOnlyRuleAndFeeFirstPaymentOrder();

        final Map<String, Object> changes = assembler.updateFrom(command("{\"productId\": 2}"), loan);

        assertThat(loan.getLoanProduct()).isSameAs(otherProduct);
        assertThat(loan.getCreditAllocationRules()).singleElement().satisfies(rule -> {
            assertThat(rule.getTransactionType()).isEqualTo(CreditAllocationTransactionType.CHARGEBACK);
            assertThat(rule.getAllocationStrategy()).isEqualTo(CreditAllocationStrategy.PRINCIPAL_ONLY);
            assertThat(rule.getAllocationTypes()).isEmpty();
        });
        assertThat(loan.getPaymentAllocationRules()).singleElement().satisfies(rule -> {
            assertThat(rule.getTransactionType()).isEqualTo(PaymentAllocationTransactionType.DEFAULT);
            assertThat(rule.getAllocationTypes()).containsExactly(WorkingCapitalPaymentAllocationType.DUE_FEE,
                    WorkingCapitalPaymentAllocationType.DUE_PENALTY, WorkingCapitalPaymentAllocationType.DUE_PRINCIPAL);
        });
        assertThat(changes).containsKeys(WorkingCapitalLoanProductConstants.creditAllocationParamName,
                WorkingCapitalLoanProductConstants.paymentAllocationParamName);
    }

    @Test
    void updateFrom_productChangeToAProductWithoutRules_removesTheLoanRules() {
        when(loanProductRepository.findById(2L)).thenReturn(Optional.of(otherProduct));

        assembler.updateFrom(command("{\"productId\": 2}"), loan);

        assertThat(loan.getCreditAllocationRules()).isEmpty();
        assertThat(loan.getPaymentAllocationRules()).isEmpty();
    }

    @Test
    void updateFrom_productChangeWithCreditAllocation_keepsTheRequestedRules() {
        when(loanProductRepository.findById(2L)).thenReturn(Optional.of(otherProduct));

        assembler.updateFrom(command("{\"productId\": 2, \"creditAllocation\": [{\"transactionType\": \"CHARGEBACK\", "
                + "\"creditAllocationStrategy\": \"RULE_BASED\", \"creditAllocationOrder\": ["
                + "{\"creditAllocationRule\": \"FEE\", \"order\": 1}, {\"creditAllocationRule\": \"PENALTY\", \"order\": 2}, "
                + "{\"creditAllocationRule\": \"PRINCIPAL\", \"order\": 3}]}]}"), loan);

        assertThat(loan.getCreditAllocationRules()).singleElement().satisfies(rule -> {
            assertThat(rule.getAllocationStrategy()).isEqualTo(CreditAllocationStrategy.RULE_BASED);
            assertThat(rule.getAllocationTypes()).containsExactly(AllocationType.FEE, AllocationType.PENALTY, AllocationType.PRINCIPAL);
        });
    }

    @Test
    void updateFrom_productChange_copiesTheChargebackSettingsOfTheNewProduct() {
        final WorkingCapitalLoanProductRelatedDetails details = new WorkingCapitalLoanProductRelatedDetails();
        details.setChargebackRaisesBreachMinimumPayment(false);
        loan.setLoanProductRelatedDetails(details);
        final WorkingCapitalLoanProductRelatedDetail otherDetail = mock(WorkingCapitalLoanProductRelatedDetail.class);
        when(otherDetail.isChargebackRaisesDelinquencyMinimumPayment()).thenReturn(false);
        when(otherDetail.isChargebackRaisesBreachMinimumPayment()).thenReturn(true);
        when(otherProduct.getRelatedDetail()).thenReturn(otherDetail);
        when(loanProductRepository.findById(2L)).thenReturn(Optional.of(otherProduct));

        assembler.updateFrom(command("{\"productId\": 2}"), loan);

        assertThat(details.isChargebackRaisesDelinquencyMinimumPayment()).isFalse();
        assertThat(details.isChargebackRaisesBreachMinimumPayment()).isTrue();
    }

    private void givenOtherProductWithPrincipalOnlyRuleAndFeeFirstPaymentOrder() {
        when(loanProductRepository.findById(2L)).thenReturn(Optional.of(otherProduct));
        when(otherProduct.getCreditAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanProductCreditAllocationRule(otherProduct,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.PRINCIPAL_ONLY, List.of())));
        when(otherProduct.getPaymentAllocationRules()).thenReturn(List.of(new WorkingCapitalLoanProductPaymentAllocationRule(otherProduct,
                PaymentAllocationTransactionType.DEFAULT, List.of(WorkingCapitalPaymentAllocationType.DUE_FEE,
                        WorkingCapitalPaymentAllocationType.DUE_PENALTY, WorkingCapitalPaymentAllocationType.DUE_PRINCIPAL))));
    }

    private void assertPaymentAllocationRuleKept() {
        assertThat(loan.getPaymentAllocationRules()).singleElement().satisfies(rule -> {
            assertThat(rule.getTransactionType()).isEqualTo(PaymentAllocationTransactionType.DEFAULT);
            assertThat(rule.getAllocationTypes()).containsExactly(WorkingCapitalPaymentAllocationType.values());
        });
    }

    private void assertRuleBasedRuleKept() {
        assertThat(loan.getCreditAllocationRules()).singleElement().satisfies(rule -> {
            assertThat(rule.getAllocationStrategy()).isEqualTo(CreditAllocationStrategy.RULE_BASED);
            assertThat(rule.getAllocationTypes()).containsExactly(AllocationType.PENALTY, AllocationType.FEE, AllocationType.PRINCIPAL);
        });
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.fromJsonElement(1L, JsonParser.parseString(json), new FromJsonHelper());
    }
}
