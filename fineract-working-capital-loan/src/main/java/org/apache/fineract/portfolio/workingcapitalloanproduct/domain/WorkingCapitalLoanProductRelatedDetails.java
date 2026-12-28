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

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Embedded;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloannearbreach.domain.WorkingCapitalNearBreach;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;

/**
 * WCLoanProductRelatedDetail encapsulates all the details of a {@link WorkingCapitalLoanProduct} that are also used and
 * persisted by a {@link WorkingCapitalLoan}.
 */
@Embeddable
@Getter
@Setter
public class WorkingCapitalLoanProductRelatedDetails {

    @Embedded
    private MonetaryCurrency currency;

    /**
     * Active contractual principal. On a loan it tracks the lifecycle: the proposed amount while the application is
     * submitted or modified, the approved amount from approval, and the amount actually disbursed from disbursement.
     * Undoing approval or disbursal restores the previous stage's value. It is not the outstanding balance - that lives
     * in {@code m_wc_loan_balance} and is published as {@code summary.principalOutstanding}. On a product this is the
     * default principal offered to new applications.
     */
    @Column(name = "principal_amount", scale = 6, precision = 19)
    private BigDecimal principal;

    @Column(name = "period_payment_rate", scale = 6, precision = 19)
    private BigDecimal periodPaymentRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_amount_calculation_strategy", nullable = false)
    private WorkingCapitalPaymentAmountCalculationStrategy paymentAmountCalculationStrategy = WorkingCapitalPaymentAmountCalculationStrategy.TPV;

    @Column(name = "annual_eir", scale = 6, precision = 19)
    private BigDecimal annualEir;

    @Column(name = "payment_amount", scale = 6, precision = 19)
    private BigDecimal paymentAmount;

    @Column(name = "repayment_every", nullable = false)
    private Integer repaymentEvery;

    @Enumerated(EnumType.STRING)
    @Column(name = "repayment_frequency_enum", nullable = false)
    private WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType;

    @Enumerated(EnumType.STRING)
    @Column(name = "amortization_type", nullable = false)
    private WorkingCapitalAmortizationType amortizationType;

    @Column(name = "npv_day_count", nullable = false)
    private Integer npvDayCount;

    @Column(name = "discount", scale = 6, precision = 19)
    private BigDecimal discount;

    @Column(name = "discount_proposed", scale = 6, precision = 19)
    private BigDecimal discountProposed;

    @Column(name = "discount_approved", scale = 6, precision = 19)
    private BigDecimal discountApproved;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delinquency_bucket_classification_id")
    private DelinquencyBucket delinquencyBucket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "breach_id")
    private WorkingCapitalBreach breach;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "near_breach_id")
    private WorkingCapitalNearBreach nearBreach;

    @Column(name = "delinquency_grace_days")
    private Integer delinquencyGraceDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "delinquency_start_type")
    private WorkingCapitalLoanDelinquencyStartType delinquencyStartType;

    @Column(name = "breach_grace_days")
    private Integer breachGraceDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "breach_start_type")
    private WorkingCapitalLoanBreachStartType breachStartType;

    /** Tells if a chargeback raises the minimum payment of the delinquency range period that contains its date. */
    @Column(name = "chargeback_raises_delinquency_min_payment", nullable = false)
    private boolean chargebackRaisesDelinquencyMinimumPayment = true;

    /** Tells if a chargeback raises the minimum payment of the breach period that contains its date. */
    @Column(name = "chargeback_raises_breach_min_payment", nullable = false)
    private boolean chargebackRaisesBreachMinimumPayment = true;

    // Clears grace days and start type that depend on a delinquency bucket
    public void clearDelinquencySettings(final Map<String, Object> changes) {
        if (this.delinquencyGraceDays != null) {
            this.delinquencyGraceDays = null;
            changes.put(WorkingCapitalLoanProductConstants.delinquencyGraceDaysParamName, null);
        }
        if (this.delinquencyStartType != null) {
            this.delinquencyStartType = null;
            changes.put(WorkingCapitalLoanProductConstants.delinquencyStartTypeParamName, null);
        }
    }

    // Clears grace days and start type that depend on a breach
    public void clearBreachSettings(final Map<String, Object> changes) {
        if (this.breachGraceDays != null) {
            this.breachGraceDays = null;
            changes.put(WorkingCapitalLoanProductConstants.breachGraceDaysParamName, null);
        }
        if (this.breachStartType != null) {
            this.breachStartType = null;
            changes.put(WorkingCapitalLoanProductConstants.breachStartTypeParamName, null);
        }
    }
}
