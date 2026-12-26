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
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.infrastructure.event.business.BusinessEventListener;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanAdjustTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanBalanceChangedBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.LoanCloseBusinessEvent;
import org.apache.fineract.infrastructure.event.business.domain.loan.transaction.LoanTransactionBusinessEvent;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;

@Slf4j
@RequiredArgsConstructor
public class LoanAccrualEventService {

    private final BusinessEventNotifierService businessEventNotifierService;
    private final LoanAccrualsProcessingService loanAccrualsProcessingService;
    private final LoanAccrualActivityProcessingService loanAccrualActivityProcessingService;

    @PostConstruct
    public void addListeners() {
        businessEventNotifierService.addPostBusinessEventListener(LoanCloseBusinessEvent.class, new LoanCloseListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanBalanceChangedBusinessEvent.class, new LoanBalanceChangedListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanTransactionBusinessEvent.class, new NpaIncomeOnReceiptListener());
        businessEventNotifierService.addPostBusinessEventListener(LoanAdjustTransactionBusinessEvent.class,
                new NpaIncomeOnReceiptUndoListener());
    }

    private final class LoanCloseListener implements BusinessEventListener<LoanCloseBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanCloseBusinessEvent event) {
            final Loan loan = event.get();
            LoanStatus status = loan.getStatus();
            if (status.isClosedObligationsMet() || status.isOverpaid()) {
                log.debug("Loan closure on accrual for loan {}", loan.getId());
                loanAccrualsProcessingService.processAccrualsOnLoanClosure(loan, true);
                loanAccrualActivityProcessingService.processAccrualActivityForLoanClosure(loan);
            }
        }
    }

    private final class LoanBalanceChangedListener implements BusinessEventListener<LoanBalanceChangedBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanBalanceChangedBusinessEvent event) {
            final Loan loan = event.get();
            LoanStatus status = loan.getStatus();
            if (status.isClosedObligationsMet() || status.isOverpaid()) {
                log.debug("Loan balance change on accrual for loan {}", loan.getId());
                loanAccrualsProcessingService.processAccrualsOnLoanClosure(loan, true);
                loanAccrualActivityProcessingService.processAccrualActivityForLoanClosure(loan);
            }
        }
    }

    /**
     * An open NPA loan does not accrue, so the income it receives is recognised on receipt. That happens only when it
     * actually receives something: a repayment-type transaction (repayment, refunds, goodwill credit, charge payment
     * and the like). Other balance changes (overdue penalties, charge add or waive, reschedule, recalculation,
     * disbursement) receive nothing and post nothing.
     */
    private final class NpaIncomeOnReceiptListener implements BusinessEventListener<LoanTransactionBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanTransactionBusinessEvent event) {
            final LoanTransaction transaction = event.get();
            if (transaction.isNotReversed() && receivesIncome(transaction.getTypeOf())) {
                // dated on the transaction, so a backdated repayment's income is dated with it
                recogniseNpaIncomeOnReceipt(transaction.getLoan(), transaction.getTransactionDate());
            }
        }
    }

    /**
     * Undoing or adjusting a repayment-type transaction changes what was received, so the on-receipt income follows.
     */
    private final class NpaIncomeOnReceiptUndoListener implements BusinessEventListener<LoanAdjustTransactionBusinessEvent> {

        @Override
        public void onBusinessEvent(LoanAdjustTransactionBusinessEvent event) {
            final LoanTransaction adjusted = event.get().getTransactionToAdjust();
            if (receivesIncome(adjusted.getTypeOf()) && !isReplay(adjusted, event.get().getNewTransactionDetail())) {
                // an adjustment that posts a new transaction receives on its date; income an undo takes back is taken
                // back on the business date, never in an earlier period
                final LoanTransaction replacement = event.get().getNewTransactionDetail();
                final LocalDate receiptDate = replacement != null && replacement.isNotReversed() ? replacement.getTransactionDate()
                        : DateUtils.getBusinessLocalDate();
                recogniseNpaIncomeOnReceipt(adjusted.getLoan(), receiptDate);
            }
        }
    }

    private void recogniseNpaIncomeOnReceipt(final Loan loan, final LocalDate receiptDate) {
        // a closing repayment is handled by the closure accrual of the balance-change listener
        if (loan.isOpen() && loan.isNpa()) {
            log.debug("Income received on NPA loan {}", loan.getId());
            loanAccrualsProcessingService.processAccrualsOnNpaLoanRepayment(loan, receiptDate);
        }
    }

    /**
     * A reprocess (a backdated transaction before this one, for example) replays a receipt with the same date and
     * amount. It receives nothing new: the transaction that caused the reprocess runs the on-receipt pass on its own
     * date, and running it here too would date that transaction's income on this later receipt.
     */
    private static boolean isReplay(final LoanTransaction adjusted, final LoanTransaction replacement) {
        return replacement != null && replacement.isNotReversed()
                && DateUtils.isEqual(replacement.getTransactionDate(), adjusted.getTransactionDate())
                && MathUtil.isEqualTo(replacement.getAmount(), adjusted.getAmount());
    }

    private static boolean receivesIncome(final LoanTransactionType type) {
        return type.isRepaymentType() || type.isChargePayment();
    }
}
