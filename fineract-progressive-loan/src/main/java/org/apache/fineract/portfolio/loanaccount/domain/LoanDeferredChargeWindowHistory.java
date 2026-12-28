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

/**
 * Window that was in effect on a deferred-charge balance before a later rebase. Backdated catch-up restores these rows
 * when {@code tillDate} is before the current {@code window_start_date}.
 */
@Entity
@Table(name = "m_loan_deferred_charge_window_history")
@Getter
@Setter
public class LoanDeferredChargeWindowHistory extends AbstractPersistableCustom<Long> {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deferred_charge_balance_id", nullable = false)
    private LoanDeferredChargeBalance balance;

    @Column(name = "applied_window_end_date")
    private LocalDate appliedWindowEndDate;

    @Column(name = "window_start_date")
    private LocalDate windowStartDate;

    @Column(name = "recognized_before_window", scale = 6, precision = 19)
    private BigDecimal recognizedBeforeWindow;

    public static LoanDeferredChargeWindowHistory snapshot(final LoanDeferredChargeBalance balance) {
        final LoanDeferredChargeWindowHistory history = new LoanDeferredChargeWindowHistory();
        history.setBalance(balance);
        history.setAppliedWindowEndDate(balance.getAppliedWindowEndDate());
        history.setWindowStartDate(balance.getWindowStartDate());
        history.setRecognizedBeforeWindow(balance.getRecognizedBeforeWindow());
        return history;
    }

    public void restoreOnto(final LoanDeferredChargeBalance balance) {
        balance.setAppliedWindowEndDate(this.appliedWindowEndDate);
        balance.setWindowStartDate(this.windowStartDate);
        balance.setRecognizedBeforeWindow(this.recognizedBeforeWindow);
    }
}
