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
package org.apache.fineract.portfolio.loanaccount.service;

import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.portfolio.charge.domain.Charge;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueChargeSnapshot;
import org.apache.fineract.portfolio.loanaccount.domain.LoanOverdueChargeSnapshotRepository;

@Slf4j
@RequiredArgsConstructor
public class LoanOverdueChargeSnapshotService {

    private final LoanOverdueChargeSnapshotRepository loanOverdueChargeSnapshotRepository;

    /**
     * Freezes the product's overdue-installment penalties onto the loan. Call once, at the first disbursement, while
     * the caller's transaction is open.
     * <p>
     * Writing no rows is a valid snapshot: it records that the product had no overdue charge at that time, so one added
     * to the product later must not reach this loan. That is why the loan also carries the snapshot date; the absence
     * of rows alone cannot tell an empty snapshot apart from a loan that predates this feature.
     */
    public void createSnapshotForFirstDisbursement(final Loan loan, final LocalDate actualDisbursementDate) {
        if (loan.getOverdueChargeSnapshotDate() != null) {
            // A loan is only ever disbursed from APPROVED for the first time once, but this guards against a retried
            // command re-entering this method within the same disbursement.
            log.debug("Loan {} already has an overdue charge snapshot taken on {}, not taking another one", loan.getId(),
                    loan.getOverdueChargeSnapshotDate());
            return;
        }
        final List<Charge> overdueCharges = loan.getLoanProduct().getCharges().stream()
                .filter(charge -> ChargeTimeType.OVERDUE_INSTALLMENT.getValue().equals(charge.getChargeTimeType()) && charge.isLoanCharge())
                .filter(Charge::isActive).filter(charge -> !charge.isDeleted()).toList();
        if (!overdueCharges.isEmpty()) {
            loanOverdueChargeSnapshotRepository
                    .saveAll(overdueCharges.stream().map(charge -> LoanOverdueChargeSnapshot.from(loan, charge)).toList());
        }
        loan.setOverdueChargeSnapshotDate(actualDisbursementDate);
    }

    /**
     * Drops the snapshot when a full undo returns the loan to APPROVED, so the next disbursement freezes whatever the
     * product says then. Undoing only the last tranche keeps the loan ACTIVE and must not call this.
     */
    public void deleteSnapshot(final Loan loan) {
        loanOverdueChargeSnapshotRepository.deleteByLoanId(loan.getId());
        loan.setOverdueChargeSnapshotDate(null);
    }
}
