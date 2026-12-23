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
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.jspecify.annotations.NonNull;

/**
 * Daily (and on-demand) deferred-charge income recognition. Mirrors the COB tillDate path of capitalized income /
 * buy-down fee amortization.
 */
public interface LoanDeferredChargeAmortizationProcessingService {

    /**
     * Recognizes deferred charge income through the end of {@code tillDate} (exclusive end = tillDate + 1, clamped to
     * each balance window). Creates at most one amortization or adjustment transaction for the loan. Also closes
     * deleted-but-not-closed balances with an AM_ADJ for already recognized amounts.
     */
    void processDeferredChargeAmortizationTillDate(@NonNull Loan loan, @NonNull LocalDate tillDate, boolean addJournal);

    /**
     * Pre charge-off: reverse Deferred Charge / amortization dated after {@code chargeOffDate} (and remove those
     * balances), create due specified-due-date deferrals with due ≤ charge-off date, then catch up amortization through
     * the charge-off date.
     */
    void processDeferredChargeAmortizationBeforeChargeOff(@NonNull Loan loan, @NonNull LocalDate chargeOffDate);

    /**
     * One-shot release of remaining unrecognized deferred charge income when the loan is closed (obligations met,
     * overpaid, or written off). Transaction date is the closed / overpaid / written-off date. Does not mark
     * non-deleted balances closed so a later reopen can recalculate against the real window.
     */
    void processDeferredChargeAmortizationOnLoanClosure(@NonNull Loan loan, boolean addJournal);

    /**
     * One-shot release of remaining deferred charge income when an external asset owner sale or transfer settles.
     * Creates specified-due-date deferrals due on or before {@code transactionDate}, then recalculates each open FLAT
     * balance to its window end (same remainder rule as closure). Transaction date is the settlement date. Does not
     * mark non-deleted balances closed so a later COB run can keep the sale release via the
     * fully-amortized-on-sale-or-closure window.
     */
    void processDeferredChargeAmortizationOnLoanSale(@NonNull Loan loan, @NonNull LocalDate transactionDate, boolean addJournal);

    /**
     * Releases remaining unrecognized deferred charge income on charge-off. Sets {@code chargedOffAmount} from
     * unrecognized per open non-deleted balance, zeros unrecognized, and links the amortization transaction(s) to the
     * charge-off with RELATED. Transaction date is the charged-off date (else business date).
     */
    void processDeferredChargeAmortizationOnLoanChargeOff(@NonNull Loan loan, @NonNull LoanTransaction chargeOffTransaction);

    /**
     * Reverses RELATED deferred-charge amortization created for the given charge-off and adds {@code chargedOffAmount}
     * back onto {@code unrecognizedAmount} (does not overwrite unrecognized of balances that were not released on
     * charge-off).
     */
    void processDeferredChargeAmortizationOnLoanUndoChargeOff(@NonNull LoanTransaction chargeOffTransaction);

    /**
     * When a charge-off is reverse-replayed, reverse RELATED deferred-charge AM / AM_ADJ on the old charge-off, restore
     * {@code charged_off} onto unrecognized, then release again against the replayed charge-off for balances whose
     * charge is not waived. For charges waived earlier, posts the AM_ADJ again against the replayed charge-off; the
     * charge whose waive caused the replay is left for its own lifecycle adjustment.
     */
    void processDeferredChargeAmortizationOnChargeOffReplay(@NonNull LoanTransaction oldChargeOff, @NonNull LoanTransaction newChargeOff);

    /**
     * Waive dated on or before the charge-off date while the loan is charged off (COB does not run on charged-off
     * loans): recalculates the balance linked by {@code ADJUSTMENT} from {@code lifecycleTransaction} to the charge-off
     * date and posts an AM_ADJ for income recognized above that target, dated on the charge-off date and RELATED to the
     * charge-off so undo charge-off reverses it. No-op otherwise.
     */
    void processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(@NonNull LoanTransaction lifecycleTransaction);

    /**
     * Closes deleted-but-not-closed balances with an AM_ADJ for already recognized amounts only. Does not recognize
     * further income on remaining open balances (used after undo-last tranche so other charges keep their unrecognized
     * amounts until the next COB).
     */
    void processDeferredChargeAmortizationForDeletedBalances(@NonNull Loan loan, @NonNull LocalDate transactionDate, boolean addJournal);
}
