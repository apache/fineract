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
package org.apache.fineract.portfolio.loanaccount.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationIncomeType;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationPeriodType;
import org.apache.fineract.portfolio.charge.domain.ChargeConfiguration;

/**
 * A loan's overdue-installment penalty configuration, frozen at the loan's first disbursement.
 * <p>
 * Overdue-installment charges don't exist on a loan until a penalty actually fires; until then the only record of their
 * configuration is the product's own {@code m_charge}/{@code m_product_loan_charge} rows, which can be edited after the
 * loan is disbursed. This row snapshots exactly those attributes, so already-disbursed loans keep the configuration
 * they were disbursed under even if the product changes afterwards.
 * <p>
 * Deliberately excluded from the snapshot: the tax group and GL account (kept live on purpose), and the charge's
 * name/currency (read through {@link #getCharge()}).
 */
@Entity
@Table(name = "m_loan_overdue_charge_snapshot")
@Getter
@Setter
public class LoanOverdueChargeSnapshot extends AbstractAuditableWithUTCDateTimeCustom<Long> implements ChargeConfiguration {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id", nullable = false)
    private Loan loan;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "charge_id", nullable = false)
    private Charge charge;

    @Column(name = "amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal amount;

    @Column(name = "charge_time_enum", nullable = false)
    private Integer chargeTimeType;

    @Column(name = "charge_calculation_enum")
    private Integer chargeCalculation;

    @Column(name = "charge_payment_mode_enum")
    private Integer chargePaymentMode;

    @Column(name = "is_penalty", nullable = false)
    private boolean penalty;

    @Column(name = "min_cap", scale = 6, precision = 19)
    private BigDecimal minCap;

    @Column(name = "max_cap", scale = 6, precision = 19)
    private BigDecimal maxCap;

    @Column(name = "fee_frequency")
    private Integer feeFrequency;

    @Column(name = "fee_interval")
    private Integer feeInterval;

    @Enumerated(EnumType.STRING)
    @Column(name = "amortization_period_type", length = 32, nullable = false)
    private ChargeAmortizationPeriodType amortizationPeriodType = ChargeAmortizationPeriodType.NONE;

    @Column(name = "amortization_days")
    private Integer amortizationDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "amortization_calculation_type", length = 32)
    private ChargeAmortizationCalculationType amortizationCalculationType;

    @Enumerated(EnumType.STRING)
    @Column(name = "amortization_income_type", length = 32)
    private ChargeAmortizationIncomeType amortizationIncomeType;

    @Override
    public Integer feeFrequency() {
        return this.feeFrequency;
    }

    @Override
    public Integer feeInterval() {
        return this.feeInterval;
    }

    /**
     * Copies the attributes an overdue-installment charge is built from off the live {@code Charge} definition, onto a
     * new snapshot row linked to {@code loan}. Mirrors {@code LoanChargeService.create}'s copy-down for the attributes
     * that method shares with this one.
     */
    public static LoanOverdueChargeSnapshot from(final Loan loan, final Charge charge) {
        final LoanOverdueChargeSnapshot snapshot = new LoanOverdueChargeSnapshot();
        snapshot.setLoan(loan);
        snapshot.setCharge(charge);
        snapshot.setAmount(charge.getAmount());
        snapshot.setChargeTimeType(charge.getChargeTimeType());
        snapshot.setChargeCalculation(charge.getChargeCalculation());
        snapshot.setChargePaymentMode(charge.getChargePaymentMode());
        snapshot.setPenalty(charge.isPenalty());
        snapshot.setMinCap(charge.getMinCap());
        snapshot.setMaxCap(charge.getMaxCap());
        snapshot.setFeeFrequency(charge.feeFrequency());
        snapshot.setFeeInterval(charge.feeInterval());
        snapshot.setAmortizationPeriodType(
                charge.getAmortizationPeriodType() == null ? ChargeAmortizationPeriodType.NONE : charge.getAmortizationPeriodType());
        snapshot.setAmortizationDays(charge.getAmortizationDays());
        snapshot.setAmortizationCalculationType(charge.getAmortizationCalculationType());
        snapshot.setAmortizationIncomeType(charge.getAmortizationIncomeType());
        return snapshot;
    }
}
