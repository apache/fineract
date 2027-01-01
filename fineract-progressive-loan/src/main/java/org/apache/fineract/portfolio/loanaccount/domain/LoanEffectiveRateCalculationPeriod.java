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
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;

@Entity
@Table(name = "m_loan_effective_rate_calculation_period")
@Getter
@Setter
public class LoanEffectiveRateCalculationPeriod extends AbstractPersistableCustom<Long> {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "calculation_id", nullable = false)
    private LoanEffectiveRateCalculation calculation;

    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "year_fraction", scale = 12, precision = 19, nullable = false)
    private BigDecimal yearFraction;

    @Column(name = "cash_flow", scale = 6, precision = 19, nullable = false)
    private BigDecimal cashFlow;

    @Column(name = "prepaid_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal prepaidAmount;

    @Column(name = "interest_earned", scale = 6, precision = 19, nullable = false)
    private BigDecimal interestEarned;

    @Column(name = "effective_income", scale = 6, precision = 19, nullable = false)
    private BigDecimal effectiveIncome;

    @Column(name = "amortization_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal amortizationAmount;

    @Column(name = "carrying_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal carryingAmount;

    @Column(name = "unrecognized_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal unrecognizedAmount;
}
