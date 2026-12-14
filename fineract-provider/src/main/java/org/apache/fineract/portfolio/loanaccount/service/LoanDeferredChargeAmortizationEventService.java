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

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanCloseBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;

/**
 * Releases remaining deferred-charge income on loan closure. {@link LoanCloseBusinessEvent} is registered as a
 * <em>post</em> listener (same as {@link LoanAccrualEventService}): {@code closeLoan} fires the pre-event while the
 * loan is still ACTIVE, so a pre listener never sees a closed status. Pay-off / write-off / overpayment go through
 * {@link LoanBalanceChangedBusinessEvent}. Charge-off listeners are out of scope here.
 */
@Slf4j
@RequiredArgsConstructor
public class LoanDeferredChargeAmortizationEventService {

    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService;
    private final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;

    @PostConstruct
    public void addListeners() {
        businessEventNotifierService.addPostBusinessEventListener(LoanCloseBusinessEvent.class, new LoanCloseListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanBalanceChangedBusinessEvent.class, new LoanBalanceChangedListener());
    }

    private boolean shouldReleaseOnClosure(final Loan loan) {
        if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
            return false;
        }
        final LoanStatus status = loan.getStatus();
        if (!(status.isClosedObligationsMet() || status.isClosedWrittenOff() || status.isOverpaid())) {
            return false;
        }
        return !loanDeferredChargeBalanceRepository.findAllByLoanIdAndClosedFalse(loan.getId()).isEmpty();
    }

    private final class LoanCloseListener implements BusinessEventListener<LoanCloseBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanCloseBusinessEvent event) {
            final Loan loan = event.get();
            if (shouldReleaseOnClosure(loan)) {
                log.debug("Loan closure on deferred charge amortization for loan {}", loan.getId());
                // closeLoan does not fire LoanBalanceChangedBusinessEvent; journals must be posted here.
                loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnLoanClosure(loan, true);
            }
        }
    }

    private final class LoanBalanceChangedListener implements BusinessEventListener<LoanBalanceChangedBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanBalanceChangedBusinessEvent event) {
            final Loan loan = event.get();
            if (shouldReleaseOnClosure(loan)) {
                log.debug("Loan balance change on deferred charge amortization for closed loan {}", loan.getId());
                loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnLoanClosure(loan, true);
            }
        }
    }
}
