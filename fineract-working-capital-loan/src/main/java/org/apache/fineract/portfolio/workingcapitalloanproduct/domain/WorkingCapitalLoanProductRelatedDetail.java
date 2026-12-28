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
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import java.util.Map;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.WorkingCapitalLoanProductConstants;

/**
 * WorkingCapitalLoanProductRelatedDetail encapsulates the core product parameters of a
 * {@link WorkingCapitalLoanProduct} that define repayment and amortization behaviour (aligned with
 * {@link org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail} by functionality).
 */
@Embeddable
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkingCapitalLoanProductRelatedDetail {

    @Enumerated(EnumType.STRING)
    @Column(name = "amortization_type", nullable = false)
    private WorkingCapitalAmortizationType amortizationType;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_amount_calculation_strategy", nullable = false)
    private WorkingCapitalPaymentAmountCalculationStrategy paymentAmountCalculationStrategy = WorkingCapitalPaymentAmountCalculationStrategy.TPV;

    @Column(name = "annual_eir", scale = 6, precision = 19)
    private BigDecimal annualEir;

    @Column(name = "payment_amount", scale = 6, precision = 19)
    private BigDecimal paymentAmount;

    @Column(name = "npv_day_count", nullable = false)
    private Integer npvDayCount;

    @Column(name = "principal_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal principal;

    @Column(name = "period_payment_rate", scale = 6, precision = 19)
    private BigDecimal periodPaymentRate;

    @Column(name = "repayment_every", nullable = false)
    private Integer repaymentEvery;

    @Enumerated(EnumType.STRING)
    @Column(name = "repayment_frequency_enum", nullable = false)
    private WorkingCapitalLoanPeriodFrequencyType repaymentFrequencyType;

    @Column(name = "discount", scale = 6, precision = 19)
    private BigDecimal discount;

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
