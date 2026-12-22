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
package org.apache.fineract.portfolio.workingcapitalloanproduct.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.JsonParser;
import java.util.List;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorkingCapitalCreditAllocationsJsonParserTest {

    private static final String RULE_BASED_ORDER = "[{\"creditAllocationRule\":\"PENALTY\",\"order\":1},"
            + "{\"creditAllocationRule\":\"FEE\",\"order\":2},{\"creditAllocationRule\":\"PRINCIPAL\",\"order\":3}]";

    private final WorkingCapitalCreditAllocationsJsonParser parser = new WorkingCapitalCreditAllocationsJsonParser(
            new WorkingCapitalCreditAllocationsValidator());

    @Test
    void returnsNullWhenTheParameterIsAbsentOrNull() {
        assertThat(parser.assembleCreditAllocationRules(command("{}"))).isNull();
        assertThat(parser.assembleCreditAllocationRules(command("{\"creditAllocation\":null}"))).isNull();
    }

    @Test
    void returnsNoRulesForAnEmptyArray() {
        assertThat(parser.assembleCreditAllocationRules(command("{\"creditAllocation\":[]}"))).isEmpty();
    }

    @Test
    void parsesPrincipalOnly() {
        final List<WorkingCapitalLoanProductCreditAllocationRule> rules = parser.assembleCreditAllocationRules(
                command("{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"PRINCIPAL_ONLY\"}]}"));
        assertThat(rules).singleElement().satisfies(rule -> {
            assertThat(rule.getTransactionType()).isEqualTo(CreditAllocationTransactionType.CHARGEBACK);
            assertThat(rule.getAllocationStrategy()).isEqualTo(CreditAllocationStrategy.PRINCIPAL_ONLY);
            assertThat(rule.getAllocationTypes()).isEmpty();
        });
    }

    @Test
    void parsesRuleBasedInTheGivenOrder() {
        final String order = "[{\"creditAllocationRule\":\"PRINCIPAL\",\"order\":3},{\"creditAllocationRule\":\"FEE\",\"order\":1},"
                + "{\"creditAllocationRule\":\"PENALTY\",\"order\":2}]";
        final List<WorkingCapitalLoanProductCreditAllocationRule> rules = parser.assembleCreditAllocationRules(command(ruleBased(order)));
        assertThat(rules).singleElement().satisfies(rule -> {
            assertThat(rule.getAllocationStrategy()).isEqualTo(CreditAllocationStrategy.RULE_BASED);
            assertThat(rule.getAllocationTypes()).containsExactly(AllocationType.FEE, AllocationType.PENALTY, AllocationType.PRINCIPAL);
        });
    }

    @Test
    void defaultsToRuleBasedWhenNoStrategyIsSent() {
        final List<WorkingCapitalLoanProductCreditAllocationRule> rules = parser.assembleCreditAllocationRules(command(
                "{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationOrder\":" + RULE_BASED_ORDER + "}]}"));
        assertThat(rules).singleElement().extracting(WorkingCapitalLoanProductCreditAllocationRule::getAllocationStrategy)
                .isEqualTo(CreditAllocationStrategy.RULE_BASED);
    }

    @ParameterizedTest
    @ValueSource(strings = { "REPAYMENT", "chargeback", "UNKNOWN", "" })
    void rejectsUnknownTransactionType(final String transactionType) {
        assertRejected("{\"creditAllocation\":[{\"transactionType\":\"" + transactionType
                + "\",\"creditAllocationStrategy\":\"PRINCIPAL_ONLY\"}]}", "wc-credit-allocation.with.not.valid.transaction.type");
    }

    @Test
    void rejectsMissingTransactionType() {
        assertRejected("{\"creditAllocation\":[{\"creditAllocationStrategy\":\"PRINCIPAL_ONLY\"}]}",
                "wc-credit-allocation.with.not.valid.transaction.type");
    }

    @Test
    void rejectsDuplicateRule() {
        assertRejected(
                "{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"PRINCIPAL_ONLY\"},"
                        + "{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"PRINCIPAL_ONLY\"}]}",
                "wc-credit-allocation.with.duplicate.transaction.type");
    }

    @Test
    void rejectsUnknownStrategy() {
        assertRejected("{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"FEE_FIRST\"}]}",
                "wc-credit-allocation.with.not.valid.credit.allocation.strategy");
    }

    @Test
    void rejectsOrderOnPrincipalOnly() {
        assertRejected(
                "{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"PRINCIPAL_ONLY\","
                        + "\"creditAllocationOrder\":" + RULE_BASED_ORDER + "}]}",
                "wc-credit-allocation.credit_allocation_order.must.not.be.provided.for.strategy");
    }

    @Test
    void rejectsRuleBasedWithoutOrder() {
        assertRejected(ruleBased("[]"), "wc-credit-allocation.rule_based.must.contain.credit_allocation_order");
        assertRejected("{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"RULE_BASED\"}]}",
                "wc-credit-allocation.rule_based.must.contain.credit_allocation_order");
    }

    @Test
    void rejectsInterest() {
        assertRejected(
                ruleBased("[{\"creditAllocationRule\":\"PENALTY\",\"order\":1},{\"creditAllocationRule\":\"FEE\",\"order\":2},"
                        + "{\"creditAllocationRule\":\"PRINCIPAL\",\"order\":3},{\"creditAllocationRule\":\"INTEREST\",\"order\":4}]"),
                "wc-credit-allocation.interest.not.supported");
    }

    @Test
    void rejectsUnknownAllocationType() {
        assertRejected(ruleBased("[{\"creditAllocationRule\":\"PENALTY\",\"order\":1},{\"creditAllocationRule\":\"FEE\",\"order\":2},"
                + "{\"creditAllocationRule\":\"OUTSTANDING\",\"order\":3}]"), "wc-credit-allocation.invalid.allocation.type");
    }

    @Test
    void rejectsMissingAllocationType() {
        assertRejected(ruleBased("[{\"creditAllocationRule\":\"PENALTY\",\"order\":1},{\"creditAllocationRule\":\"FEE\",\"order\":2}]"),
                "wc-credit-allocation-order.must.contain.3.entries");
    }

    @Test
    void rejectsDuplicatedAllocationType() {
        assertRejected(
                ruleBased("[{\"creditAllocationRule\":\"PENALTY\",\"order\":1},{\"creditAllocationRule\":\"FEE\",\"order\":2},"
                        + "{\"creditAllocationRule\":\"FEE\",\"order\":3}]"),
                "wc-credit-allocation.must.not.have.duplicate.allocation.rule");
    }

    @Test
    void rejectsOrdersOutsideOneToThree() {
        assertRejected(ruleBased("[{\"creditAllocationRule\":\"PENALTY\",\"order\":1},{\"creditAllocationRule\":\"FEE\",\"order\":2},"
                + "{\"creditAllocationRule\":\"PRINCIPAL\",\"order\":4}]"), "wc-credit-allocation.invalid.order");
    }

    @Test
    void rejectsMissingOrder() {
        assertRejected(ruleBased("[{\"creditAllocationRule\":\"PENALTY\",\"order\":1},{\"creditAllocationRule\":\"FEE\",\"order\":2},"
                + "{\"creditAllocationRule\":\"PRINCIPAL\"}]"), "wc-credit-allocation-order.order.required");
    }

    private static String ruleBased(final String order) {
        return "{\"creditAllocation\":[{\"transactionType\":\"CHARGEBACK\",\"creditAllocationStrategy\":\"RULE_BASED\","
                + "\"creditAllocationOrder\":" + order + "}]}";
    }

    private void assertRejected(final String json, final String expectedCode) {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> parser.assembleCreditAllocationRules(command(json)));
        assertThat(exception.getErrors()).singleElement()
                .satisfies(error -> assertThat(error.getUserMessageGlobalisationCode()).isEqualTo(expectedCode));
    }

    private JsonCommand command(final String json) {
        return JsonCommand.from(json, JsonParser.parseString(json), new FromJsonHelper(), null, 1L, 2L, 3L, 4L, null, null, null, null,
                null, null, null, null, null);
    }
}
