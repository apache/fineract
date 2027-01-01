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

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.Getter;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Entity
@Table(name = "m_loan_effective_rate_calculation")
@Getter
@Setter
public class LoanEffectiveRateCalculation extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @Version
    private Long version;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id", nullable = false)
    private Loan loan;

    @Column(name = "as_of_date", nullable = false)
    private LocalDate asOfDate;

    @Column(name = "effective_rate", scale = 12, precision = 19)
    private BigDecimal effectiveRate;

    @Column(name = "carrying_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal carryingAmount;

    @Column(name = "unrecognized_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal unrecognizedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", length = 64, nullable = false)
    private LoanEffectiveRateCalculationTrigger triggerType;

    @OneToMany(mappedBy = "calculation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("fromDate")
    private List<LoanEffectiveRateCalculationPeriod> periods = new ArrayList<>();

    @OneToMany(mappedBy = "calculation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<LoanEffectiveRateCalculationCharge> charges = new ArrayList<>();

    public void addPeriod(final LoanEffectiveRateCalculationPeriod period) {
        period.setCalculation(this);
        periods.add(period);
    }

    public void addCharge(final LoanEffectiveRateCalculationCharge charge) {
        charge.setCalculation(this);
        charges.add(charge);
    }

    public Optional<LoanEffectiveRateCalculationCharge> findCharge(final LoanDeferredChargeBalance balance) {
        return charges.stream().filter(charge -> balance.getId() != null && balance.getId().equals(charge.getBalance().getId()))
                .findFirst();
    }
}
