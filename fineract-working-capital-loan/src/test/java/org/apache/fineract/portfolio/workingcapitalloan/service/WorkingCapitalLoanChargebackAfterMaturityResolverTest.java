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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.ChargebackAfterMaturity;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The loan owes 1,100 from 1 January: 1,000 disbursed and a discount fee of 100. */
class WorkingCapitalLoanChargebackAfterMaturityResolverTest {

    private static final Long LOAN_ID = 1L;

    private final WorkingCapitalLoanTransactionRepository repository = mock(WorkingCapitalLoanTransactionRepository.class);
    private final WorkingCapitalLoan loan = new WorkingCapitalLoan();
    private final List<Booked> booked = new ArrayList<>();
    private final WorkingCapitalLoanChargedBackChargeTracker chargedBackChargeTracker = mock(
            WorkingCapitalLoanChargedBackChargeTracker.class);
    private final WorkingCapitalLoanChargebackAfterMaturityResolver underTest = new WorkingCapitalLoanChargebackAfterMaturityResolver(
            repository, chargedBackChargeTracker);

    @BeforeEach
    void setUp() {
        loan.setId(LOAN_ID);
        when(repository.fetchTransactionDateAndAmount(eq(LOAN_ID), any()))
                .thenAnswer(invocation -> amounts(invocation.getArgument(1), Booked::amount));
        when(repository.fetchChargebackDateAndAmountDueAgain(LOAN_ID))
                .thenAnswer(invocation -> amounts(List.of(LoanTransactionType.CHARGEBACK), Booked::dueAgain));
        when(repository.fetchTransactionDateAndAmountWithoutCharges(eq(LOAN_ID), any()))
                .thenAnswer(invocation -> amounts(invocation.getArgument(1), Booked::amount));
        when(repository.findActiveChargebackAmounts(LOAN_ID))
                .thenAnswer(invocation -> amounts(List.of(LoanTransactionType.CHARGEBACK), Booked::amount));
        book(LoanTransactionType.DISBURSEMENT, 1, "1000");
        book(LoanTransactionType.DISCOUNT_FEE, 1, "100");
    }

    @Test
    void aLoanWithoutAChargebackNeedsOneQuery() {
        repay(6, "1100");

        assertThat(underTest.resolve(loan)).isEmpty();

        verify(repository, never()).fetchTransactionDateAndAmount(any(), any());
    }

    @Test
    void onlyTheFirstChargebackAfterAPayoffIsAfterTheMaturityDate() {
        repay(6, "500");
        chargeback(8, "100");
        repay(10, "700");
        chargeback(10, "20");
        repay(10, "20");
        chargeback(15, "20");
        chargeback(16, "20");
        repay(20, "40");
        chargeback(21, "20");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(15, 10), afterMaturity(21, 20));
    }

    @Test
    void aRepaymentOnTheChargebackDateKeepsTheChargeback() {
        repay(6, "1100");
        chargeback(15, "50");
        repay(15, "50");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(15, 6));
    }

    @Test
    void aChargebackThatTheOverpaymentPaysInFullIsNotInTheResult() {
        repay(6, "1200");
        book(LoanTransactionType.CHARGEBACK, 15, "60", "0");
        chargeback(16, "50", "10");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(16, 6));
    }

    @Test
    void theRefundOfTheFullOverpaymentKeepsTheLoanPaidOff() {
        repay(6, "1150");
        book(LoanTransactionType.CREDIT_BALANCE_REFUND, 10, "50");
        chargeback(15, "50");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(15, 6));
    }

    /** The repayment was lowered after the refund, so a part of the refund is principal owed again. */
    @Test
    void aLoanThatOwesARefundedPrincipalIsNotPaidOff() {
        repay(6, "1100");
        book(LoanTransactionType.CREDIT_BALANCE_REFUND, 10, "50");
        chargeback(15, "50");

        assertThat(underTest.resolve(loan)).isEmpty();
    }

    @Test
    void aPartialRepaymentOfARefundedPrincipalDoesNotPayTheLoanOff() {
        repay(6, "1100");
        book(LoanTransactionType.CREDIT_BALANCE_REFUND, 10, "50");
        repay(12, "20");
        chargeback(15, "50");

        assertThat(underTest.resolve(loan)).isEmpty();
    }

    /** The chargeback comes between the payoff and the refund, so nothing was owed on its date. */
    @Test
    void aLaterRefundDoesNotChangeAnEarlierChargeback() {
        repay(6, "1100");
        chargeback(15, "50");
        book(LoanTransactionType.CREDIT_BALANCE_REFUND, 16, "20");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(15, 6));
    }

    @Test
    void theSecondChargebackIsInTheTermWhenARefundedPrincipalWasRepaid() {
        repay(6, "1100");
        book(LoanTransactionType.CREDIT_BALANCE_REFUND, 10, "50");
        repay(12, "50");
        chargeback(15, "50");
        chargeback(20, "50");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(15, 12));
    }

    /** The loan owes nothing while it is overpaid, and the overpayment lowers the principal of a later chargeback. */
    @Test
    void thePrincipalOwedFollowsTheTransactionsOfEachDate() {
        repay(6, "1050");
        repay(8, "100");
        book(LoanTransactionType.CREDIT_BALANCE_REFUND, 10, "20");
        chargeback(15, "200");
        repay(15, "40");

        assertThat(underTest.amountOwedByDate(loan).values()).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("1100"), new BigDecimal("50"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("130"));
    }

    /** The payment of a charged-back fee is not in the amounts without charges, so the tracker gives it. */
    @Test
    void theRepaidChargedBackFeePaysTheLoanOff() {
        final WorkingCapitalLoanBalance balance = WorkingCapitalLoanBalance.createFor(loan);
        balance.setFeeChargedBack(BigDecimal.TEN);
        loan.setBalance(balance);
        when(chargedBackChargeTracker.reductions(loan))
                .thenReturn(List.of(new TransactionDateAndAmountHolder(LocalDate.of(2026, 1, 20), BigDecimal.TEN)));
        repay(6, "1100");
        chargeback(15, "10");
        chargeback(25, "10");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(15, 6), afterMaturity(25, 20));
        assertThat(underTest.amountOwedByDate(loan).values()).usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("1100"), BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN);
    }

    @Test
    void aLaterDiscountFeeAdjustmentDoesNotMoveThePayoffDateBack() {
        repay(6, "1000");
        chargeback(15, "200");
        book(LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, 20, "100");

        assertThat(underTest.resolve(loan)).isEmpty();
    }

    @Test
    void aDiscountFeeAdjustmentCanPayTheLoanOff() {
        repay(6, "1000");
        book(LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT, 10, "100");
        chargeback(15, "200");

        assertThat(underTest.resolve(loan)).containsExactly(afterMaturity(15, 10));
    }

    private void repay(final int day, final String amount) {
        book(LoanTransactionType.REPAYMENT, day, amount);
    }

    private void chargeback(final int day, final String amount) {
        chargeback(day, amount, amount);
    }

    private void chargeback(final int day, final String amount, final String principal) {
        book(LoanTransactionType.CHARGEBACK, day, amount, principal);
    }

    private void book(final LoanTransactionType type, final int day, final String amount) {
        book(type, day, amount, amount);
    }

    private void book(final LoanTransactionType type, final int day, final String amount, final String principal) {
        booked.add(new Booked(type, LocalDate.of(2026, 1, day), new BigDecimal(amount), new BigDecimal(principal)));
    }

    private List<TransactionDateAndAmountHolder> amounts(final List<LoanTransactionType> types, final Function<Booked, BigDecimal> amount) {
        return booked.stream().filter(transaction -> types.contains(transaction.type()))
                .map(transaction -> new TransactionDateAndAmountHolder(transaction.date(), amount.apply(transaction))).toList();
    }

    private static ChargebackAfterMaturity afterMaturity(final int chargebackDay, final int maturityDay) {
        return new ChargebackAfterMaturity(LocalDate.of(2026, 1, chargebackDay), LocalDate.of(2026, 1, maturityDay));
    }

    private record Booked(LoanTransactionType type, LocalDate date, BigDecimal amount, BigDecimal dueAgain) {
    }
}
