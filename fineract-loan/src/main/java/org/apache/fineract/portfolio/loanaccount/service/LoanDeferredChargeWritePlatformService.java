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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;

/**
 * Creates {@code DEFERRED_CHARGE} transactions and deferred charge balances when an amortized loan charge becomes
 * effective.
 */
public interface LoanDeferredChargeWritePlatformService {

    /**
     * Creates a deferred charge transaction and balance for {@code loanCharge} when it is amortized. No-op when the
     * charge is not amortized, waived, the transaction date is after the business date, or a non-deleted (open or
     * closed) balance already exists. A specified-due-date charge due after the business date is created only when
     * {@code transactionDate} is on or before the business date (termination, closure or charge-off).
     * <p>
     * Charge adjustments made before the charge became effective reduce the new balance, and their journal entries move
     * from fee income to deferred income. When the accounting is closed for the date of a charge adjustment, it stays
     * on fee income and does not change the balance.
     *
     * @param transactionDate
     *            date of the DEFERRED_CHARGE transaction (disbursement date, charge due date, or early-recognition
     *            event date)
     */
    void createForEffectiveCharge(Loan loan, LoanCharge loanCharge, LocalDate transactionDate);

    /**
     * Creates Deferred Charge for each active amortized specified-due-date charge with due date on or before
     * {@code asOfDate}, dated the due date. When {@code recognizeNotYetDueOnAsOfDate} is true, also creates charges due
     * after {@code asOfDate}, dated {@code asOfDate}. No-op per charge when a non-deleted balance already exists.
     */
    void createDueSpecifiedDueDateDeferrals(Loan loan, LocalDate asOfDate, boolean recognizeNotYetDueOnAsOfDate);

    /**
     * Same as {@link #createDueSpecifiedDueDateDeferrals(Loan, LocalDate, boolean)}. When
     * {@code skipChargesSubmittedAfterAsOfDate} is true, a not-yet-due charge submitted after {@code asOfDate} is left
     * until its due date. That skip is used only for contract termination.
     */
    void createDueSpecifiedDueDateDeferrals(Loan loan, LocalDate asOfDate, boolean recognizeNotYetDueOnAsOfDate,
            boolean skipChargesSubmittedAfterAsOfDate);

    /**
     * Removes all deferred charge balances for the loan (e.g. after undo disbursement returns the loan to approved).
     */
    void resetBalance(Long loanId);

    /**
     * Reverses the {@code DEFERRED_CHARGE} transaction of the non-deleted (open or closed) deferred charge balance of
     * the given loan charge and soft-deletes the balance (e.g. a tranche charge deactivated on undo last disbursal).
     *
     * @return the reversed transaction, so the caller can post its journal entries; empty when the charge has no
     *         non-deleted (open or closed) balance
     */
    Optional<LoanTransaction> reverseForLoanCharge(Long loanChargeId);

    /**
     * When an amortized charge is waived or charge-adjusted on an open loan, grows {@code amount_adjustment} from that
     * date, sets unrecognized = amount − amount_adjustment − already amortized (clipped at zero), and links
     * {@code ADJUSTMENT} from {@code lifecycleTransaction} to the deferred charge base transaction so the next COB can
     * recalculate via {@code findAdjustments}. While charged off, a waive uses that open-loan path only when this waive
     * dropped the fee from charge-off; otherwise the waive is a no-op. The waive date is not used. A charge adjustment
     * dated on or after the charge-off date grows {@code amount_adjustment} and reduces {@code charged_off} by the same
     * amount. No-op when the charge is not amortized or there is no open deferred balance.
     */
    void applyChargeLifecycleAdjustment(LoanCharge loanCharge, LoanTransaction lifecycleTransaction, BigDecimal adjustmentAmount);

    /**
     * Same as {@link #applyChargeLifecycleAdjustment(LoanCharge, LoanTransaction, BigDecimal)}.
     * {@code chargeOffDroppedTheWaivedFee} is true when this waive reverse-replayed the charge-off and dropped the
     * waived fee from it.
     */
    void applyChargeLifecycleAdjustment(LoanCharge loanCharge, LoanTransaction lifecycleTransaction, BigDecimal adjustmentAmount,
            boolean chargeOffDroppedTheWaivedFee);

    /**
     * Restores {@code amount_adjustment} after undo waive / reverse charge adjustment. On an open loan recalculates
     * unrecognized the same way as apply. While charged off, restores {@code charged_off}. The caller of undo waive
     * then replays the charge-off, which settles the balance again. Uses the {@code ADJUSTMENT} relation from
     * {@code lifecycleTransaction} to find the balance. No-op when none.
     * <p>
     * After the undo of a refund the later refunds of the charge are split again, because the income that it reversed
     * is available for them. Their journal entries are posted again when the split changes.
     */
    void restoreChargeLifecycleAdjustment(LoanTransaction lifecycleTransaction);

    /**
     * Charge refund of an amortized charge: recognized income is reversed first, the still-deferred remainder grows
     * {@code amount_adjustment}, and the refund stores that deferred amount in the unrecognized portion, including
     * zero. Journals are posted after this split. The recognized income is the income recognized before the refund date
     * that earlier refunds of the charge did not reverse yet. Refunds dated later are split again.
     * <p>
     * A changed charge refund can be dated before an existing charge-off. Its deferred part then cancels the
     * charged-off amount.
     */
    void applyChargeRefund(LoanCharge loanCharge, LoanTransaction chargeRefundTransaction);

    /**
     * Fee refund of down-payment fees: the refund is allocated across those fees in proportion to their original
     * amounts. Each amortized fee with an open deferred balance uses the same recognized-then-deferred reverse. When
     * the journal entries of the fee refund are already posted, they are posted again with the split. Refunds dated
     * later are split again.
     * <p>
     * A fee refund dated before the charge-off cancels a part of the charged-off amount. The caller must then settle
     * the release of the charge-off again.
     */
    void applyFeeRefund(LoanTransaction feeRefundTransaction);

    /**
     * Takes a fee refund that was reversed or replaced by a replay out of {@code amount_adjustment}, and splits the new
     * fee refund again when its amount changed. Refunds dated later are split again too. No-op when the old fee refund
     * has no stored split, or when the replay kept the amount: the new fee refund then keeps the split of the old one.
     *
     * @param newFeeRefund
     *            the fee refund that replaced the old one, or null when nothing replaced it
     */
    void reapplyFeeRefund(LoanTransaction oldFeeRefund, LoanTransaction newFeeRefund);
}
