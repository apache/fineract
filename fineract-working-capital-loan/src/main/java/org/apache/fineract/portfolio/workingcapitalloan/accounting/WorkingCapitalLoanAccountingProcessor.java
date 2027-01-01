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
package org.apache.fineract.portfolio.workingcapitalloan.accounting;

import java.math.BigDecimal;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;

public interface WorkingCapitalLoanAccountingProcessor {

    void postJournalEntries(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn, WorkingCapitalLoanTransactionAllocation allocation,
            boolean isChargedOff);

    /**
     * Posts the entries of a charge waiver.
     *
     * @param unaccruedAmount
     *            the part of the waived amount that has no accrual and gets none, because the waiver stops it
     */
    void postJournalEntriesForChargeWaiver(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn,
            WorkingCapitalLoanTransactionAllocation allocation, BigDecimal unaccruedAmount, boolean isChargedOff);

    /**
     * {@link #restateJournalEntries}'s counterpart for a charge waiver. A replay can remove the charge-off before the
     * waiver, and the entries of the waiver then go to other accounts.
     */
    void restateJournalEntriesForChargeWaiver(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn,
            WorkingCapitalLoanTransactionAllocation allocation, BigDecimal unaccruedAmount, boolean isChargedOff);

    /**
     * Posts the entries for the part of an overpayment that pays a new charge: a debit to the overpayment liability and
     * a credit to the fee and penalty receivables. The entries belong to the repayment that made the overpayment, but
     * they have the current business date, because the overpayment pays the charge on that date. The entries that the
     * repayment already has do not change.
     */
    void postJournalEntriesForChargesPaidByOverpayment(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction repayment,
            BigDecimal feePortion, BigDecimal penaltyPortion);

    void postReversalJournalEntries(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn);

    /**
     * Replaces a surviving transaction's stale journal entries with a fresh set posted from its recomputed allocation.
     * Called after a reprocess re-allocates the still-active transactions (e.g. following a credit-balance-refund-aware
     * undo), so their booking-time entries no longer match the corrected split. The allocation carries the full split,
     * including the overpayment portion.
     */
    void restateJournalEntries(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn,
            WorkingCapitalLoanTransactionAllocation allocation, boolean isChargedOff);

    void postJournalEntriesForDiscountFeeAmortization(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn, boolean isChargedOff);

    /**
     * {@link #restateJournalEntries}'s counterpart for a discount-fee-amortization transaction: replaces its stale
     * journal entries with a fresh set posted from its recomputed {@code transactionAmount} (a no-op if the ledger
     * already reflects that amount). Used to replay the charge-off's final lump-sum amortization in place when a
     * backdated discount-fee adjustment reprocess changes what it should have been.
     */
    void restateJournalEntriesForDiscountFeeAmortization(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn, boolean isChargedOff);

    /**
     * {@link #restateJournalEntriesForDiscountFeeAmortization}'s counterpart for a discount-fee-amortization-adjustment
     * transaction.
     */
    void restateJournalEntriesForDiscountFeeAmortizationAdjustment(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn,
            boolean isChargedOff);

    void postJournalEntriesForDiscountFeeAmortizationAdjustment(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn,
            boolean isChargedOff);

    void postJournalEntriesForDiscountFee(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn);

    void postJournalEntriesForDiscountFeeAdjustment(WorkingCapitalLoan loan, WorkingCapitalLoanTransaction txn);
}
