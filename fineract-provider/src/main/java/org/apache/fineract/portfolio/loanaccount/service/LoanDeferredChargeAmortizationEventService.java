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
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanCloseBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.charge.LoanWaiveChargeUndoBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeOffPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeOffPreBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionContractTerminationPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionFeeRefundPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanUndoChargeOffBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanUndoContractTerminationBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.investor.domain.ExternalAssetOwnerTransferLoanMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;

/**
 * Releases remaining deferred-charge income on loan closure and charge-off. {@link LoanCloseBusinessEvent} is
 * registered as a <em>post</em> listener (same as {@link LoanAccrualEventService}): {@code closeLoan} fires the
 * pre-event while the loan is still ACTIVE, so a pre listener never sees a closed status. Pay-off / write-off /
 * overpayment go through {@link LoanBalanceChangedBusinessEvent}. Charge-off uses Pre / Post / Undo listeners, the same
 * as {@link LoanCapitalizedIncomeAmortizationEventService}.
 */
@Slf4j
@RequiredArgsConstructor
public class LoanDeferredChargeAmortizationEventService {

    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanDeferredChargeAmortizationProcessingService loanDeferredChargeAmortizationProcessingService;
    private final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    private final ExternalAssetOwnerTransferLoanMappingRepository externalAssetOwnerTransferLoanMappingRepository;
    private final LoanDeferredChargeWritePlatformService loanDeferredChargeWritePlatformService;

    @PostConstruct
    public void addListeners() {
        businessEventNotifierService.addPostBusinessEventListener(LoanCloseBusinessEvent.class, new LoanCloseListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanBalanceChangedBusinessEvent.class, new LoanBalanceChangedListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanChargeOffPostBusinessEvent.class, new LoanChargeOffEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoChargeOffBusinessEvent.class,
                new LoanUndoChargeOffEventListener());
        businessEventNotifierService.addPreBusinessEventListener(LoanChargeOffPreBusinessEvent.class, new LoanChargeOffPreEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanAdjustTransactionBusinessEvent.class,
                new LoanAdjustTransactionListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanWaiveChargeUndoBusinessEvent.class,
                new LoanWaiveChargeUndoListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionContractTerminationPostBusinessEvent.class,
                new LoanContractTerminationListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoContractTerminationBusinessEvent.class,
                new LoanUndoContractTerminationListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionFeeRefundPostBusinessEvent.class,
                new LoanFeeRefundListener());
    }

    /**
     * Sold loans stay ACTIVE. When an undo restores unrecognized income that the sale released, the next COB run would
     * reverse part of the sale release and start daily amortization again. Release the restored income on the business
     * date instead, while the loan is still sold.
     */
    private void releaseRestoredIncomeOnSoldLoan(final Loan loan) {
        if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization() || loan.isChargedOff() || !loan.getStatus().isActive()) {
            return;
        }
        externalAssetOwnerTransferLoanMappingRepository.findByLoanId(loan.getId()).ifPresent(mapping -> {
            log.debug("Release restored deferred charge income on sold loan {}", loan.getId());
            loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationAfterLoanSale(loan,
                    mapping.getOwnerTransfer().getSettlementDate(), DateUtils.getBusinessLocalDate(), true);
        });
    }

    private boolean shouldReleaseOnClosure(final Loan loan) {
        if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
            return false;
        }
        // Charge-off already released remaining unrecognized; closure must not recalculate AM/AM_ADJ against that
        // release.
        if (loan.isChargedOff()) {
            return false;
        }
        final LoanStatus status = loan.getStatus();
        return status.isClosedObligationsMet() || status.isClosedWrittenOff() || status.isOverpaid();
    }

    private boolean hasOpenBalances(final Loan loan) {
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

    private final class LoanChargeOffEventListener implements BusinessEventListener<LoanChargeOffPostBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanChargeOffPostBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            final Loan loan = loanTransaction.getLoan();
            if (loan.getLoanProductRelatedDetail().isEnableChargeAmortization() && loan.isChargedOff() && loanTransaction.isChargeOff()
                    && hasOpenBalances(loan)) {
                log.debug("Loan charge-off on deferred charge amortization for loan {}", loan.getId());
                loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnLoanChargeOff(loan, loanTransaction);
            }
        }
    }

    private final class LoanChargeOffPreEventListener implements BusinessEventListener<LoanChargeOffPreBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanChargeOffPreBusinessEvent event) {
            final Loan loan = event.get();
            if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
                return;
            }
            final LocalDate chargeOffDate = event.getChargeOffDate() != null ? event.getChargeOffDate() : DateUtils.getBusinessLocalDate();
            log.debug("Loan pre charge-off deferred charge amortization for loan {} through {}", loan.getId(), chargeOffDate);
            loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationBeforeChargeOff(loan, chargeOffDate);
        }
    }

    private final class LoanUndoChargeOffEventListener implements BusinessEventListener<LoanUndoChargeOffBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanUndoChargeOffBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            final Loan loan = loanTransaction.getLoan();
            final LoanStatus status = loan.getStatus();
            if (loan.getLoanProductRelatedDetail().isEnableChargeAmortization() && loanTransaction.getTypeOf().isChargeOff()
                    && !(loan.isChargedOff() || status.isClosedObligationsMet() || status.isClosedWrittenOff() || status.isOverpaid())) {
                log.debug("Loan undo charge-off on deferred charge amortization for loan {}", loan.getId());
                loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnLoanUndoChargeOff(loanTransaction);
                releaseRestoredIncomeOnSoldLoan(loan);
            }
        }
    }

    /**
     * Charge-off reverse-replay replaces the charge-off transaction. Reverse RELATED deferred-charge release on the old
     * charge-off and re-release against the new one when still applicable. When the replay leaves nothing to charge
     * off, only reverse the release. A reversed or replayed fee refund changes its part of the deferred income. Undo of
     * a waive, a charge adjustment, a charge refund or a fee refund on a sold loan releases the restored income again.
     */
    private final class LoanAdjustTransactionListener implements BusinessEventListener<LoanAdjustTransactionBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanAdjustTransactionBusinessEvent event) {
            final LoanTransaction oldTransaction = event.get().getTransactionToAdjust();
            final LoanTransaction newTransaction = event.get().getNewTransactionDetail();
            if (oldTransaction == null) {
                return;
            }
            // A reverse-replay also sends this event, but it does not change the deferred balance. Only a manual undo
            // or change does.
            if (oldTransaction.isManuallyAdjustedOrReversed() && (oldTransaction.getTypeOf().isWaiveCharges()
                    || oldTransaction.getTypeOf().isChargeAdjustment() || oldTransaction.getTypeOf().isChargeRefund())) {
                releaseRestoredIncomeOnSoldLoan(oldTransaction.getLoan());
                return;
            }
            if (oldTransaction.isFeeRefund()) {
                final Loan loan = oldTransaction.getLoan();
                if (loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
                    loanDeferredChargeWritePlatformService.reapplyFeeRefund(oldTransaction, newTransaction);
                    releaseRestoredIncomeOnSoldLoan(loan);
                }
                return;
            }
            // Old charge-off is already reversed here, so use typeOf (isChargeOff excludes reversed).
            if (!oldTransaction.getTypeOf().isChargeOff()) {
                return;
            }
            final Loan loan = oldTransaction.getLoan();
            if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
                return;
            }
            if (newTransaction == null || newTransaction.isReversed()) {
                // The replay left nothing to charge off, so the loan is not charged off anymore.
                if (!loan.isChargedOff()) {
                    log.debug("Lift of charge-off on deferred charge amortization for loan {}", loan.getId());
                    loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnChargeOffLift(oldTransaction);
                }
                return;
            }
            if (!newTransaction.getTypeOf().isChargeOff()) {
                return;
            }
            log.debug("Replay deferred charge amortization after charge-off reverse-replay for loan {}", loan.getId());
            loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnChargeOffReplay(oldTransaction,
                    newTransaction);
        }
    }

    /**
     * Splits every new fee refund: automatic, manual, and the one a replay creates for a refund that had none.
     */
    private final class LoanFeeRefundListener implements BusinessEventListener<LoanTransactionFeeRefundPostBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanTransactionFeeRefundPostBusinessEvent event) {
            final LoanTransaction feeRefund = event.get();
            if (feeRefund.getLoan().getLoanProductRelatedDetail().isEnableChargeAmortization()) {
                loanDeferredChargeWritePlatformService.applyFeeRefund(feeRefund);
                loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(feeRefund);
            }
        }
    }

    private final class LoanWaiveChargeUndoListener implements BusinessEventListener<LoanWaiveChargeUndoBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanWaiveChargeUndoBusinessEvent event) {
            releaseRestoredIncomeOnSoldLoan(event.get().getLoan());
        }
    }

    private final class LoanContractTerminationListener
            implements BusinessEventListener<LoanTransactionContractTerminationPostBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanTransactionContractTerminationPostBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            final Loan loan = loanTransaction.getLoan();
            if (loan.getLoanProductRelatedDetail().isEnableChargeAmortization() && loan.isContractTermination()
                    && loanTransaction.getTypeOf().isContractTermination()) {
                final LocalDate terminationDate = loanTransaction.getTransactionDate() != null ? loanTransaction.getTransactionDate()
                        : DateUtils.getBusinessLocalDate();
                // Future-dated termination keeps daily amortization until the termination date; COB releases then.
                if (terminationDate.isAfter(DateUtils.getBusinessLocalDate())) {
                    log.debug("Skipping deferred charge release for future-dated contract termination on loan {} dated {}", loan.getId(),
                            terminationDate);
                    return;
                }
                // Create specified-due-date deferrals even when no balance exists yet: a charge due on or after the
                // termination date is recognized on the termination date.
                log.debug("Loan contract termination on deferred charge amortization for loan {}", loan.getId());
                loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnContractTermination(loan,
                        loanTransaction);
            }
        }
    }

    private final class LoanUndoContractTerminationListener implements BusinessEventListener<LoanUndoContractTerminationBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanUndoContractTerminationBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            final Loan loan = loanTransaction.getLoan();
            if (loan.getLoanProductRelatedDetail().isEnableChargeAmortization() && loanTransaction.getTypeOf().isContractTermination()
                    && !loan.isContractTermination()) {
                log.debug("Loan undo contract termination on deferred charge amortization for loan {}", loan.getId());
                loanDeferredChargeAmortizationProcessingService.processDeferredChargeAmortizationOnUndoContractTermination(loanTransaction);
                releaseRestoredIncomeOnSoldLoan(loan);
            }
        }
    }
}
