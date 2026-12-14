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
     * One-shot release of remaining unrecognized deferred charge income when the loan is closed (obligations met,
     * overpaid, or written off). Transaction date is the closed / overpaid / written-off date. Does not mark
     * non-deleted balances closed so a later reopen can recalculate against the real window.
     */
    void processDeferredChargeAmortizationOnLoanClosure(@NonNull Loan loan, boolean addJournal);

    /**
     * Closes deleted-but-not-closed balances with an AM_ADJ for already recognized amounts only. Does not recognize
     * further income on remaining open balances (used after undo-last tranche so other charges keep their unrecognized
     * amounts until the next COB).
     */
    void processDeferredChargeAmortizationForDeletedBalances(@NonNull Loan loan, @NonNull LocalDate transactionDate, boolean addJournal);
}
