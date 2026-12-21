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
     * Creates a deferred charge transaction and balance for {@code loanCharge} when it is amortized and already
     * effective. No-op when the charge is not amortized, waived, a future-dated specified-due-date charge, or a
     * non-deleted (open or closed) balance already exists.
     * <p>
     * Charge adjustments made before the charge became effective reduce the new balance, and their journal entries move
     * from fee income to deferred income. When the accounting is closed for the date of a charge adjustment, it stays
     * on fee income and does not change the balance.
     *
     * @param transactionDate
     *            date of the DEFERRED_CHARGE transaction (disbursement date or charge due date)
     */
    void createForEffectiveCharge(Loan loan, LoanCharge loanCharge, LocalDate transactionDate);

    /**
     * Creates Deferred Charge for each active amortized specified-due-date charge with due date on or before
     * {@code asOfDate} (no-op per charge when a non-deleted balance already exists).
     */
    void createDueSpecifiedDueDateDeferrals(Loan loan, LocalDate asOfDate);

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
     * recalculate via {@code findAdjustments}. While charged off, a waive dated on or before the charge-off date is
     * handled the same way, because the replayed charge-off no longer includes the fee; a waive dated later is a no-op
     * on the balance. A charge adjustment dated on or after the charge-off date grows {@code amount_adjustment} and
     * reduces {@code charged_off} by the same amount. No-op when the charge is not amortized or there is no open
     * deferred balance.
     */
    void applyChargeLifecycleAdjustment(LoanCharge loanCharge, LoanTransaction lifecycleTransaction, BigDecimal adjustmentAmount);

    /**
     * Restores {@code amount_adjustment} after undo waive / reverse charge adjustment. On an open loan recalculates
     * unrecognized the same way as apply; while charged off also restores {@code charged_off}. Uses the
     * {@code ADJUSTMENT} relation from {@code lifecycleTransaction} to find the balance. No-op when none.
     */
    void restoreChargeLifecycleAdjustment(LoanTransaction lifecycleTransaction);
}
