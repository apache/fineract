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
package org.apache.fineract.cob.loan;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeAmortizationProcessingService;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeWritePlatformService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class DeferredChargeAmortizationBusinessStep implements LoanCOBBusinessStep {

    private final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;
    private final LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService;

    @Transactional
    @Override
    public Loan execute(final Loan loan) {
        if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization() || loan.isChargedOff()) {
            // Charge-off already created and released remaining unrecognized. Later charges added while charged off
            // are still not deferred.
            return loan;
        }

        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        loanDeferredChargeWritePlatformService.createDueSpecifiedDueDateDeferrals(loan, businessDate, false);
        if (loan.isContractTermination()) {
            releaseContractTerminationIfDue(loan, businessDate);
        }
        loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationTillDate(loan, businessDate, true);
        return loan;
    }

    /**
     * Future-dated termination keeps daily amortization until the termination date. On and after that date, create any
     * specified-due-date deferral still missing, catch up balances dated before the termination date, and release
     * remaining income on the termination date. A charge added after termination waits until its due date. Already
     * released balances are left for the following tillDate run so a later charge adjustment posts AM_ADJ on the
     * adjustment date.
     */
    private void releaseContractTerminationIfDue(final Loan loan, final LocalDate businessDate) {
        final LoanTransaction termination = loan.findContractTerminationTransaction();
        if (termination == null) {
            return;
        }
        final LocalDate terminationDate = termination.getTransactionDate() != null ? termination.getTransactionDate() : businessDate;
        if (businessDate.isBefore(terminationDate)) {
            return;
        }
        loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnContractTermination(loan, termination);
    }

    @Override
    public String getEnumStyledName() {
        return "DEFERRED_CHARGE_AMORTIZATION";
    }

    @Override
    public String getHumanReadableName() {
        return "Deferred Charge amortization";
    }
}
