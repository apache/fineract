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
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanBuyDownFeeTransactionCreatedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeOffPostBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanChargeOffPreBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanUndoChargeOffBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;

@Slf4j
@RequiredArgsConstructor
public class LoanBuyDownFeeAmortizationEventService {

    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanBuyDownFeeAmortizationProcessingService loanBuyDownFeeAmortizationProcessingService;
    private final BuyDownFeeAmortizationStrategyService buyDownFeeAmortizationStrategyService;

    @PostConstruct
    public void addListeners() {
        // The close command changes the loan status between the pre event and the post event.
        // Only the post event sees the closed status.
        businessEventNotifierService.addPostBusinessEventListener(LoanCloseBusinessEvent.class, new LoanCloseListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanBuyDownFeeTransactionCreatedBusinessEvent.class,
                new LoanBuyDownFeeTransactionListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent.class,
                new LoanBuyDownFeeAdjustmentTransactionListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanAdjustTransactionBusinessEvent.class,
                new LoanAdjustTransactionListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanBalanceChangedBusinessEvent.class, new LoanBalanceChangedListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanChargeOffPostBusinessEvent.class, new LoanChargeOffEventListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanUndoChargeOffBusinessEvent.class,
                new LoanUndoChargeOffEventListener());
        businessEventNotifierService.addPreBusinessEventListener(LoanChargeOffPreBusinessEvent.class, new LoanChargeOffPreEventListener());
    }

    /**
     * Closure recognition and IMMEDIATE recognition both recognize remaining unrecognized amounts. Guard so that at
     * most one of them runs. IMMEDIATE only applies when the product is IMMEDIATE and the loan is already sold.
     */
    private void processBuyDownFeeAmortizationAfterFeeChange(final Loan loan, final LoanTransaction buyDownFeeRelatedTransaction,
            final LocalDate transactionDate) {
        if (!loan.getLoanProductRelatedDetail().isEnableBuyDownFee()) {
            return;
        }
        final LoanStatus status = loan.getStatus();
        if (status.isClosedObligationsMet() || status.isClosedWrittenOff() || status.isOverpaid()) {
            log.debug("Loan buy down fee change on buy down fee amortization for closed loan {}", loan.getId());
            loanBuyDownFeeAmortizationProcessingService.processBuyDownFeeAmortizationOnLoanClosure(loan, true);
        } else if (buyDownFeeAmortizationStrategyService.shouldRecognizeImmediately(loan)) {
            log.debug("Immediate buy down fee amortization for loan {}", loan.getId());
            loanBuyDownFeeAmortizationProcessingService.processBuyDownFeeAmortizationImmediately(loan, buyDownFeeRelatedTransaction,
                    transactionDate, true);
        }
    }

    private final class LoanCloseListener implements BusinessEventListener<LoanCloseBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanCloseBusinessEvent event) {
            final Loan loan = event.get();
            final LoanStatus status = loan.getStatus();
            if (loan.getLoanProductRelatedDetail().isEnableBuyDownFee()
                    && (status.isClosedObligationsMet() || status.isClosedWrittenOff() || status.isOverpaid())) {
                log.debug("Loan closure on buy down fee amortization for loan {}", loan.getId());
                loanBuyDownFeeAmortizationProcessingService.processBuyDownFeeAmortizationOnLoanClosure(loan, true);
            }
        }
    }

    private final class LoanBalanceChangedListener implements BusinessEventListener<LoanBalanceChangedBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanBalanceChangedBusinessEvent event) {
            final Loan loan = event.get();
            final LoanStatus status = loan.getStatus();
            if (loan.getLoanProductRelatedDetail().isEnableBuyDownFee()
                    && (status.isClosedObligationsMet() || status.isClosedWrittenOff() || status.isOverpaid())) {
                log.debug("Loan balance change on buy down fee amortization for loan {}", loan.getId());
                loanBuyDownFeeAmortizationProcessingService.processBuyDownFeeAmortizationOnLoanClosure(loan, true);
            }
        }
    }

    private final class LoanBuyDownFeeTransactionListener implements BusinessEventListener<LoanBuyDownFeeTransactionCreatedBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanBuyDownFeeTransactionCreatedBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            processBuyDownFeeAmortizationAfterFeeChange(loanTransaction.getLoan(), loanTransaction, loanTransaction.getTransactionDate());
        }
    }

    private final class LoanBuyDownFeeAdjustmentTransactionListener
            implements BusinessEventListener<LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanBuyDownFeeAdjustmentTransactionCreatedBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            processBuyDownFeeAmortizationAfterFeeChange(loanTransaction.getLoan(), loanTransaction, loanTransaction.getTransactionDate());
        }
    }

    private final class LoanAdjustTransactionListener implements BusinessEventListener<LoanAdjustTransactionBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanAdjustTransactionBusinessEvent event) {
            final LoanTransaction transactionToAdjust = event.get().getTransactionToAdjust();
            final boolean isTransactionBuyDownFeeRelated = transactionToAdjust.isBuyDownFee()
                    || transactionToAdjust.isBuyDownFeeAdjustment();
            if (!isTransactionBuyDownFeeRelated) {
                return;
            }
            processBuyDownFeeAmortizationAfterFeeChange(transactionToAdjust.getLoan(), transactionToAdjust,
                    DateUtils.getBusinessLocalDate());
        }
    }

    private final class LoanChargeOffEventListener implements BusinessEventListener<LoanChargeOffPostBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanChargeOffPostBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            final Loan loan = loanTransaction.getLoan();
            if (loan.getLoanProductRelatedDetail().isEnableBuyDownFee() && loan.isChargedOff() && loanTransaction.isChargeOff()) {
                log.debug("Loan charge-off on buy down fee amortization for loan {}", loan.getId());
                loanBuyDownFeeAmortizationProcessingService.processBuyDownFeeAmortizationOnLoanChargeOff(loan, loanTransaction);
            }
        }
    }

    private final class LoanChargeOffPreEventListener implements BusinessEventListener<LoanChargeOffPreBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanChargeOffPreBusinessEvent event) {
            final Loan loan = event.get();
            if (loan.getLoanProductRelatedDetail().isEnableBuyDownFee()) {
                log.debug("Loan pre charge-off buy down fee amortization for loan {}", loan.getId());
                loanBuyDownFeeAmortizationProcessingService.processBuyDownFeeAmortizationTillDate(loan, DateUtils.getBusinessLocalDate(),
                        true);
            }
        }
    }

    private final class LoanUndoChargeOffEventListener implements BusinessEventListener<LoanUndoChargeOffBusinessEvent> {

        @Override
        public void onBusinessEvent(final LoanUndoChargeOffBusinessEvent event) {
            final LoanTransaction loanTransaction = event.get();
            final Loan loan = loanTransaction.getLoan();
            final LoanStatus status = loan.getStatus();
            if (loan.getLoanProductRelatedDetail().isEnableBuyDownFee() && loanTransaction.getTypeOf().isChargeOff()
                    && !(loan.isChargedOff() || status.isClosedObligationsMet() || status.isClosedWrittenOff() || status.isOverpaid())) {
                log.debug("Loan undo charge-off on buy down fee amortization for loan {}", loan.getId());
                loanBuyDownFeeAmortizationProcessingService.processBuyDownFeeAmortizationOnLoanUndoChargeOff(loanTransaction);
            }
        }
    }
}
