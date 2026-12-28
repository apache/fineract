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
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fineract.infrastructure.core.domain.AbstractAuditableWithUTCDateTimeCustom;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "m_wc_loan_breach_schedule", uniqueConstraints = {
        @UniqueConstraint(columnNames = { "wc_loan_id", "period_number" }, name = "uc_wc_breach_schedule_loan_period") })
public class WorkingCapitalLoanBreachSchedule extends AbstractAuditableWithUTCDateTimeCustom<Long> {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "wc_loan_id", nullable = false)
    private WorkingCapitalLoan loan;

    @Column(name = "period_number", nullable = false)
    private Integer periodNumber;

    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @Column(name = "to_date", nullable = false)
    private LocalDate toDate;

    @Column(name = "number_of_days")
    private Integer numberOfDays;

    @Column(name = "min_payment_amount", scale = 6, precision = 19)
    private BigDecimal minPaymentAmount;

    @Column(name = "base_min_payment_amount", scale = 6, precision = 19)
    private BigDecimal baseMinPaymentAmount;

    @Column(name = "chargeback_amount", scale = 6, precision = 19, nullable = false)
    private BigDecimal chargebackAmount = BigDecimal.ZERO;

    @Column(name = "paid_amount", scale = 6, precision = 19)
    private BigDecimal paidAmount;

    @Column(name = "outstanding_amount", scale = 6, precision = 19)
    private BigDecimal outstandingAmount;

    @Column(name = "near_breach")
    private Boolean nearBreach;

    @Column(name = "breach")
    private Boolean breach;

    @Column(name = "reset", nullable = false)
    private boolean reset;

    /**
     * The end date that the previous period had before a chargeback after the maturity date started this period. It is
     * null when a chargeback did not start this period. The undo of the chargeback gives the date back to the previous
     * period.
     */
    @Column(name = "previous_to_date_before_chargeback")
    private LocalDate previousToDateBeforeChargeback;

    /**
     * A chargeback after the maturity date started this period on the chargeback date. The start date does not move,
     * and there can be a gap between the previous period and this one.
     */
    public boolean isStartedByChargeback() {
        return previousToDateBeforeChargeback != null;
    }
}
