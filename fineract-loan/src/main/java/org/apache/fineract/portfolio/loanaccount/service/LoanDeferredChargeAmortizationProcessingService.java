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
     * balances), create specified-due-date deferrals due on or before the charge-off date and also not-yet-due charges
     * dated the charge-off date, then catch up amortization through the charge-off date. Catch-up skips a charge whose
     * due date is after the charge-off date. Stores the window end of each balance, because the charge-off can shorten
     * the loan.
     */
    void processDeferredChargeAmortizationBeforeChargeOff(@NonNull Loan loan, @NonNull LocalDate chargeOffDate);

    /**
     * Creates specified-due-date deferrals still missing, including charges due after the close date, then one-shot
     * releases remaining unrecognized deferred charge income when the loan is closed (obligations met, overpaid, or
     * written off). Transaction date is the closed / overpaid / written-off date. Does not mark non-deleted balances
     * closed so a later reopen can recalculate against the real window.
     */
    void processDeferredChargeAmortizationOnLoanClosure(@NonNull Loan loan, boolean addJournal);

    /**
     * One-shot release of remaining deferred charge income when an external asset owner sale or transfer settles.
     * Creates specified-due-date deferrals due on or before {@code transactionDate}, then releases remaining
     * unrecognized income (FLAT to window end, EFFECTIVE_RATE remaining unrecognized). Transaction date is the
     * settlement date. Does not mark non-deleted balances closed so a later COB run can keep the sale release via the
     * fully-amortized-on-sale-or-closure window.
     */
    void processDeferredChargeAmortizationOnLoanSale(@NonNull Loan loan, @NonNull LocalDate transactionDate, boolean addJournal);

    /**
     * Releases the remaining deferred charge income again when a later action (undo of a charge-off, a contract
     * termination, a waive or a charge adjustment) restored it on a loan that is still sold. Applies only to the
     * charges that the sale on {@code settlementDate} included. A charge added or effective after
     * {@code settlementDate} keeps its daily COB amortization. The release has the date {@code transactionDate}.
     */
    void processDeferredChargeAmortizationAfterLoanSale(@NonNull Loan loan, @NonNull LocalDate settlementDate,
            @NonNull LocalDate transactionDate, boolean addJournal);

    /**
     * Releases remaining unrecognized deferred charge income on charge-off. Sets {@code chargedOffAmount} from
     * unrecognized per open non-deleted balance, zeros unrecognized, and links the amortization transaction(s) to the
     * charge-off with RELATED. Transaction date is the charged-off date (else business date).
     */
    void processDeferredChargeAmortizationOnLoanChargeOff(@NonNull Loan loan, @NonNull LoanTransaction chargeOffTransaction);

    /**
     * Reverses RELATED deferred-charge amortization created for the given charge-off and adds {@code chargedOffAmount}
     * back onto {@code unrecognizedAmount} (does not overwrite unrecognized of balances that were not released on
     * charge-off). Also reverses a specified-due-date Deferred Charge RELATED to that charge-off and created before the
     * charge due date; if that due date has already arrived, recreates it dated the due date.
     */
    void processDeferredChargeAmortizationOnLoanUndoChargeOff(@NonNull LoanTransaction chargeOffTransaction);

    /**
     * When a replay leaves nothing to charge off and lifts the charge-off, reverses the deferred-charge AM / AM_ADJ
     * RELATED to it and restores the balances, as undo charge-off does. The charge whose waive caused the replay is
     * left for its own lifecycle adjustment.
     */
    void processDeferredChargeAmortizationOnChargeOffLift(@NonNull LoanTransaction liftedChargeOff);

    /**
     * When a charge-off is reverse-replayed, reverses the deferred-charge AM / AM_ADJ RELATED to the old charge-off and
     * settles each balance again on the replayed charge-off: AM_ADJ for income recognized above the charge-off date
     * target or AM for income missing below it, then AM for the rest of the deferred income. Adjustments made before
     * the charge-off reduce the release. Charge adjustments made after it do not, because they debit fee income. The
     * charge whose waive or changed charge adjustment caused the replay is left for its own lifecycle adjustment.
     */
    void processDeferredChargeAmortizationOnChargeOffReplay(@NonNull LoanTransaction oldChargeOff, @NonNull LoanTransaction newChargeOff);

    /**
     * For a waive or a changed charge adjustment made on a charged-off loan, but effective before the charge-off (COB
     * does not run on charged-off loans): settles the balance linked by {@code ADJUSTMENT} from
     * {@code lifecycleTransaction} on the charge-off date, as the charge-off replay does. The posted transactions are
     * RELATED to the charge-off so undo charge-off reverses them, except the AM for missing income. No-op otherwise.
     * <p>
     * A new fee refund or a changed charge refund dated before the charge-off settles all balances of the loan again,
     * because a fee refund can change more than one of them.
     */
    void processDeferredChargeAmortizationOnChargedOffLifecycleAdjustment(@NonNull LoanTransaction lifecycleTransaction);

    /**
     * Closes deleted-but-not-closed balances with an AM_ADJ for already recognized amounts only. Does not recognize
     * further income on remaining open balances (used after undo-last tranche so other charges keep their unrecognized
     * amounts until the next COB).
     */
    void processDeferredChargeAmortizationForDeletedBalances(@NonNull Loan loan, @NonNull LocalDate transactionDate, boolean addJournal);

    /**
     * Contract termination: create specified-due-date deferrals still missing, including charges due after the
     * termination date, catch up amortization of balances dated before the termination date, then release remaining
     * unrecognized income in one shot dated the termination date. The release is RELATED to the termination
     * transaction. Balances stay not closed and {@code chargedOffAmount} is unchanged. After that release, a later COB
     * recognizes restored unrecognized on the COB date without linking it to termination.
     */
    void processDeferredChargeAmortizationOnContractTermination(@NonNull Loan loan, @NonNull LoanTransaction terminationTransaction);

    /**
     * Reverses only the RELATED deferred-charge release created for contract termination and restores unrecognized from
     * that mapping. Catch-up amortization on the termination date stays. Also reverses a specified-due-date Deferred
     * Charge RELATED to that termination and created before the charge due date; if that due date has already arrived,
     * recreates it dated the due date. Income already recognized on a later due date stays.
     */
    void processDeferredChargeAmortizationOnUndoContractTermination(@NonNull LoanTransaction terminationTransaction);
}
