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

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.List;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationTypeListConverter;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;

/**
 * The loan's own copy of a credit allocation rule, taken from the product when the loan application is created or given
 * on the application as an override. A later product update does not change it.
 */
@Entity
@Table(name = "m_wc_loan_credit_allocation_rule", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "wc_loan_id", "transaction_type" }, name = "uq_m_wc_loan_credit_allocation_rule") })
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkingCapitalLoanCreditAllocationRule extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wc_loan_id", nullable = false)
    private WorkingCapitalLoan wcLoan;

    @Column(name = "transaction_type", nullable = false)
    @Enumerated(EnumType.STRING)
    private CreditAllocationTransactionType transactionType;

    @Column(name = "allocation_strategy", nullable = false)
    @Enumerated(EnumType.STRING)
    private CreditAllocationStrategy allocationStrategy;

    /** The allocation order for {@link CreditAllocationStrategy#RULE_BASED}; empty for the other strategies. */
    @Convert(converter = AllocationTypeListConverter.class)
    @Column(name = "allocation_types")
    private List<AllocationType> allocationTypes;

    /**
     * Resolves the credit allocation strategy for credit transactions of the given type. Without a configured rule the
     * whole amount goes to principal, so that case resolves to {@link CreditAllocationStrategy#PRINCIPAL_ONLY}, as
     * {@code LoanCreditAllocationRule.resolveAllocationStrategy} does for progressive loans.
     */
    public static CreditAllocationStrategy resolveAllocationStrategy(final List<WorkingCapitalLoanCreditAllocationRule> rules,
            final LoanTransactionType transactionType) {
        if (rules == null) {
            return CreditAllocationStrategy.PRINCIPAL_ONLY;
        }
        return rules.stream().filter(rule -> rule.getTransactionType().getLoanTransactionType() == transactionType).findFirst()
                .map(WorkingCapitalLoanCreditAllocationRule::getAllocationStrategy).orElse(CreditAllocationStrategy.PRINCIPAL_ONLY);
    }
}
