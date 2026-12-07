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

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.fund.domain.Fund;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationTransactionType;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.domain.WorkingCapitalNearBreach;

/**
 * Working Capital Loan Product entity. This is a separate entity from the standard LoanProduct to provide flexibility
 * for configuring Working Capital loan products without impacting existing loan products.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "m_wc_loan_product", uniqueConstraints = { @UniqueConstraint(columnNames = { "name" }, name = "unq_wc_loan_product_name"),
        @UniqueConstraint(columnNames = { "external_id" }, name = "unq_wc_loan_product_external_id"),
        @UniqueConstraint(columnNames = { "short_name" }, name = "unq_wc_loan_product_short_name") })
public class WorkingCapitalLoanProduct extends AbstractPersistableCustom<Long> {

    // Details category
    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "short_name", nullable = false)
    private String shortName;

    @Column(name = "external_id", length = 100)
    private ExternalId externalId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fund_id")
    private Fund fund;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delinquency_bucket_classification_id")
    private DelinquencyBucket delinquencyBucket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "breach_id")
    private WorkingCapitalBreach breach;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "near_breach_id")
    private WorkingCapitalNearBreach nearBreach;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "close_date")
    private LocalDate closeDate;

    @Column(name = "description")
    private String description;

    // Accounting
    @Enumerated(EnumType.STRING)
    @Column(name = "accounting_type", nullable = false)
    private WorkingCapitalAccountingRuleType accountingRule;

    // Currency (MonetaryCurrency is @Embeddable)
    @Embedded
    private MonetaryCurrency currency;

    // Core product parameters
    @Embedded
    private WorkingCapitalLoanProductRelatedDetail relatedDetail;

    // Min/max constraints
    @Embedded
    private WorkingCapitalLoanProductMinMaxConstraints minMaxConstraints;

    // Payment allocation rules
    @OneToMany(cascade = CascadeType.ALL, mappedBy = "wcProduct", orphanRemoval = true, fetch = FetchType.EAGER)
    private List<WorkingCapitalLoanProductPaymentAllocationRule> paymentAllocationRules = new ArrayList<>();

    // Credit allocation rules (chargeback)
    @OneToMany(cascade = CascadeType.ALL, mappedBy = "wcProduct", orphanRemoval = true, fetch = FetchType.LAZY)
    private List<WorkingCapitalLoanProductCreditAllocationRule> creditAllocationRules = new ArrayList<>();

    // Configurable attributes
    @OneToOne(cascade = CascadeType.ALL, mappedBy = "wcProduct", orphanRemoval = true, fetch = FetchType.EAGER)
    private WorkingCapitalLoanProductConfigurableAttributes configurableAttributes;

    public WorkingCapitalLoanProduct(final String name, final String shortName, final ExternalId externalId, final Fund fund,
            final DelinquencyBucket delinquencyBucket, final LocalDate startDate, final LocalDate closeDate, final String description,
            final WorkingCapitalAccountingRuleType accountingRule, final MonetaryCurrency currency,
            final WorkingCapitalLoanProductRelatedDetail relatedDetail, final WorkingCapitalLoanProductMinMaxConstraints minMaxConstraints,
            final List<WorkingCapitalLoanProductPaymentAllocationRule> paymentAllocationRules,
            final WorkingCapitalLoanProductConfigurableAttributes configurableAttributes, final WorkingCapitalBreach breach,
            final WorkingCapitalNearBreach nearBreach) {
        this.name = name;
        this.shortName = shortName;
        this.externalId = externalId;
        this.fund = fund;
        this.delinquencyBucket = delinquencyBucket;
        this.breach = breach;
        this.nearBreach = nearBreach;
        this.startDate = startDate;
        this.closeDate = closeDate;
        this.description = description;
        this.accountingRule = accountingRule;
        this.currency = currency;
        this.relatedDetail = relatedDetail;
        this.minMaxConstraints = minMaxConstraints;
        this.paymentAllocationRules = paymentAllocationRules;
        if (this.paymentAllocationRules != null) {
            for (WorkingCapitalLoanProductPaymentAllocationRule rule : this.paymentAllocationRules) {
                rule.setWcProduct(this);
            }
        }
        this.configurableAttributes = configurableAttributes;
        if (this.configurableAttributes != null) {
            this.configurableAttributes.setWcProduct(this);
        }
    }

    /**
     * Replaces the credit allocation rules with {@code newRules}, matched by transaction type: a rule of a type that is
     * still requested is updated in place, a rule of a type that is no longer requested is removed.
     */
    public void replaceCreditAllocationRules(final List<WorkingCapitalLoanProductCreditAllocationRule> newRules) {
        final Map<CreditAllocationTransactionType, WorkingCapitalLoanProductCreditAllocationRule> requested = new EnumMap<>(
                CreditAllocationTransactionType.class);
        newRules.forEach(rule -> requested.put(rule.getTransactionType(), rule));
        this.creditAllocationRules.removeIf(existing -> !requested.containsKey(existing.getTransactionType()));
        for (final WorkingCapitalLoanProductCreditAllocationRule newRule : requested.values()) {
            final WorkingCapitalLoanProductCreditAllocationRule existing = this.creditAllocationRules.stream()
                    .filter(rule -> rule.getTransactionType() == newRule.getTransactionType()).findFirst().orElse(null);
            if (existing != null) {
                existing.setAllocationStrategy(newRule.getAllocationStrategy());
                existing.setAllocationTypes(newRule.getAllocationTypes());
            } else {
                newRule.setWcProduct(this);
                this.creditAllocationRules.add(newRule);
            }
        }
    }

    public void updatePaymentAllocationRules(final List<WorkingCapitalLoanProductPaymentAllocationRule> newRules) {
        if (newRules != null) {
            this.paymentAllocationRules.clear();
            this.paymentAllocationRules.addAll(newRules);
        }
    }

}
