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
package org.apache.fineract.accounting.journalentry.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.accounting.common.AccountingConstants.AccrualAccountsForSavings;
import org.apache.fineract.accounting.journalentry.data.SavingsDTO;
import org.apache.fineract.accounting.journalentry.data.SavingsTransactionDTO;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.service.SavingsEnumerations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccrualBasedAccountingProcessorForSavingsTest {

    private static final Long OFFICE_ID = 1L;
    private static final Long SAVINGS_PRODUCT_ID = 10L;
    private static final Long SAVINGS_ID = 100L;
    private static final String TRANSACTION_ID = "200";
    private static final String CURRENCY_CODE = "USD";
    private static final LocalDate POSTING_DATE = LocalDate.of(2021, 8, 31);

    @Mock
    private AccountingProcessorHelper helper;
    @Mock
    private Office office;

    @InjectMocks
    private AccrualBasedAccountingProcessorForSavings processor;

    @Test
    void interestPostingThatPaysDownAnOverdraftComesOutOfInterestPayable() {
        when(helper.getOfficeById(OFFICE_ID)).thenReturn(office);

        // 19.18 posted to an account overdrawn by 10: 10 pays down the overdraft and 9.18 goes to the balance
        processor.createJournalEntriesForSavings(savingsWith(interestPosting(new BigDecimal("19.18"), BigDecimal.TEN, false)));

        // the Post Interest job debits Interest Payable for both parts too, as both book from SavingsInterestPostingLegs
        verify(helper).createCashBasedJournalEntriesAndReversalsForSavings(office, CURRENCY_CODE,
                AccrualAccountsForSavings.INTEREST_PAYABLE.getValue(), AccrualAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL.getValue(),
                SAVINGS_PRODUCT_ID, null, SAVINGS_ID, TRANSACTION_ID, POSTING_DATE, BigDecimal.TEN, false);
        verify(helper).createCashBasedJournalEntriesAndReversalsForSavings(office, CURRENCY_CODE,
                AccrualAccountsForSavings.INTEREST_PAYABLE.getValue(), AccrualAccountsForSavings.SAVINGS_CONTROL.getValue(),
                SAVINGS_PRODUCT_ID, null, SAVINGS_ID, TRANSACTION_ID, POSTING_DATE, new BigDecimal("9.18"), false);
        verify(helper, never()).createCashBasedJournalEntriesAndReversalsForSavings(any(), any(),
                eq(AccrualAccountsForSavings.INTEREST_ON_SAVINGS.getValue()), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void reversalMirrorsTheStoredEntriesInsteadOfRebuildingThem() {
        when(helper.getOfficeById(OFFICE_ID)).thenReturn(office);

        processor.createJournalEntriesForSavings(savingsWith(interestPosting(new BigDecimal("19.18"), BigDecimal.TEN, true)));

        verify(helper).createJournalEntriesForReversedSavingsTransaction(TRANSACTION_ID, POSTING_DATE);
        verify(helper, never()).createCashBasedJournalEntriesAndReversalsForSavings(any(), any(), any(), any(), any(), any(), any(), any(),
                any(), any(), any());
    }

    @Test
    void interestChargedOnAnOverdrawnAccountIsDebitedToTheOverdraftPortfolio() {
        postOverdraftInterest(BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO);

        verifyDebit(AccrualAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL, BigDecimal.TEN);
        verifyCredit(AccrualAccountsForSavings.INCOME_FROM_INTEREST, BigDecimal.TEN);
        verifyEntries(1, 1);
    }

    @Test
    void interestThatTakesAnAccountIntoOverdraftIsSplitBetweenTheBalanceAndTheOverdraftPortfolio() {
        // 10 of interest on a balance of 4: 4 comes out of the balance and 6 is overdrawn
        postOverdraftInterest(BigDecimal.TEN, new BigDecimal("6"), BigDecimal.ZERO);

        verifyDebit(AccrualAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL, new BigDecimal("6"));
        verifyDebit(AccrualAccountsForSavings.SAVINGS_CONTROL, new BigDecimal("4"));
        verifyCredit(AccrualAccountsForSavings.INCOME_FROM_INTEREST, BigDecimal.TEN);
        verifyEntries(2, 1);
    }

    @Test
    void overdraftInterestCoveredByTheBalanceIsDebitedToSavingsControl() {
        postOverdraftInterest(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO);

        verifyDebit(AccrualAccountsForSavings.SAVINGS_CONTROL, BigDecimal.TEN);
        verifyCredit(AccrualAccountsForSavings.INCOME_FROM_INTEREST, BigDecimal.TEN);
        verifyEntries(1, 1);
    }

    @Test
    void accruedOverdraftInterestClearsInterestReceivableInsteadOfBeingIncomeAgain() {
        // more is accrued than posted, as when the accruals run past the posting period
        postOverdraftInterest(BigDecimal.TEN, BigDecimal.TEN, new BigDecimal("10.33"));

        verifyDebit(AccrualAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL, BigDecimal.TEN);
        verifyCredit(AccrualAccountsForSavings.INTEREST_RECEIVABLE, BigDecimal.TEN);
        verifyEntries(1, 1);
    }

    @Test
    void overdraftInterestAccruedOnlyInPartIsIncomeForTheRest() {
        postOverdraftInterest(BigDecimal.TEN, BigDecimal.TEN, new BigDecimal("7"));

        verifyDebit(AccrualAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL, BigDecimal.TEN);
        verifyCredit(AccrualAccountsForSavings.INTEREST_RECEIVABLE, new BigDecimal("7"));
        verifyCredit(AccrualAccountsForSavings.INCOME_FROM_INTEREST, new BigDecimal("3"));
        verifyEntries(1, 2);
    }

    @Test
    void postingsAheadOfTheAccrualsLeaveNothingToClear() {
        // earlier postings used more than the accruals hold, as when interest is posted before it is accrued
        postOverdraftInterest(BigDecimal.TEN, BigDecimal.TEN, new BigDecimal("-5"));

        verifyDebit(AccrualAccountsForSavings.OVERDRAFT_PORTFOLIO_CONTROL, BigDecimal.TEN);
        verifyCredit(AccrualAccountsForSavings.INCOME_FROM_INTEREST, BigDecimal.TEN);
        verifyEntries(1, 1);
    }

    private void postOverdraftInterest(final BigDecimal amount, final BigDecimal overdraftAmount, final BigDecimal unpostedAccrued) {
        when(helper.getOfficeById(OFFICE_ID)).thenReturn(office);
        when(helper.getUnpostedAccruedOverdraftInterest(SAVINGS_PRODUCT_ID, SAVINGS_ID)).thenReturn(unpostedAccrued);

        processor.createJournalEntriesForSavings(savingsWith(overdraftInterest(amount, overdraftAmount)));
    }

    private void verifyDebit(final AccrualAccountsForSavings account, final BigDecimal amount) {
        verify(helper).createAccrualBasedDebitJournalEntriesAndReversalsForSavings(office, CURRENCY_CODE, account.getValue(),
                SAVINGS_PRODUCT_ID, null, SAVINGS_ID, TRANSACTION_ID, POSTING_DATE, amount, false);
    }

    private void verifyCredit(final AccrualAccountsForSavings account, final BigDecimal amount) {
        verify(helper).createAccrualBasedCreditJournalEntriesAndReversalsForSavings(office, CURRENCY_CODE, account.getValue(),
                SAVINGS_PRODUCT_ID, null, SAVINGS_ID, TRANSACTION_ID, POSTING_DATE, amount, false);
    }

    private void verifyEntries(final int debits, final int credits) {
        verify(helper, times(debits)).createAccrualBasedDebitJournalEntriesAndReversalsForSavings(any(), any(), any(), any(), any(), any(),
                any(), any(), any(), any());
        verify(helper, times(credits)).createAccrualBasedCreditJournalEntriesAndReversalsForSavings(any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any());
    }

    private static SavingsDTO savingsWith(final SavingsTransactionDTO transaction) {
        return new SavingsDTO(SAVINGS_ID, SAVINGS_PRODUCT_ID, OFFICE_ID, CURRENCY_CODE, false, true, List.of(transaction));
    }

    private static SavingsTransactionDTO interestPosting(final BigDecimal amount, final BigDecimal overdraftAmount,
            final boolean reversed) {
        return new SavingsTransactionDTO(OFFICE_ID, null, TRANSACTION_ID, POSTING_DATE,
                SavingsEnumerations.transactionType(SavingsAccountTransactionType.INTEREST_POSTING), amount, reversed, List.of(), List.of(),
                overdraftAmount, false, List.of());
    }

    private static SavingsTransactionDTO overdraftInterest(final BigDecimal amount, final BigDecimal overdraftAmount) {
        return new SavingsTransactionDTO(OFFICE_ID, null, TRANSACTION_ID, POSTING_DATE,
                SavingsEnumerations.transactionType(SavingsAccountTransactionType.OVERDRAFT_INTEREST), amount, false, List.of(), List.of(),
                overdraftAmount, false, List.of());
    }
}
