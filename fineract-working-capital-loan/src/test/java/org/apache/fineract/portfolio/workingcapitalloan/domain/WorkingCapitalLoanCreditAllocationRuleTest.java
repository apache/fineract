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
package org.apache.fineract.portfolio.workingcapitalloan.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.junit.jupiter.api.Test;

class WorkingCapitalLoanCreditAllocationRuleTest {

    @Test
    void resolvesPrincipalOnlyWithoutRules() {
        assertThat(WorkingCapitalLoanCreditAllocationRule.resolveAllocationStrategy(null, LoanTransactionType.CHARGEBACK))
                .isEqualTo(CreditAllocationStrategy.PRINCIPAL_ONLY);
        assertThat(WorkingCapitalLoanCreditAllocationRule.resolveAllocationStrategy(List.of(), LoanTransactionType.CHARGEBACK))
                .isEqualTo(CreditAllocationStrategy.PRINCIPAL_ONLY);
    }

    @Test
    void resolvesTheStrategyOfTheChargebackRule() {
        final List<WorkingCapitalLoanCreditAllocationRule> rules = List.of(new WorkingCapitalLoanCreditAllocationRule(null,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.RULE_BASED,
                List.of(AllocationType.PENALTY, AllocationType.FEE, AllocationType.PRINCIPAL)));
        assertThat(WorkingCapitalLoanCreditAllocationRule.resolveAllocationStrategy(rules, LoanTransactionType.CHARGEBACK))
                .isEqualTo(CreditAllocationStrategy.RULE_BASED);
    }

    @Test
    void resolvesPrincipalOnlyForATransactionTypeWithoutRule() {
        final List<WorkingCapitalLoanCreditAllocationRule> rules = List.of(new WorkingCapitalLoanCreditAllocationRule(null,
                CreditAllocationTransactionType.CHARGEBACK, CreditAllocationStrategy.RULE_BASED, List.of()));
        assertThat(WorkingCapitalLoanCreditAllocationRule.resolveAllocationStrategy(rules, LoanTransactionType.REPAYMENT))
                .isEqualTo(CreditAllocationStrategy.PRINCIPAL_ONLY);
    }
}
