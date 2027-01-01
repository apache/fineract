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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.persistence.FlushModeHandler;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

class LoanBalanceServiceTest {

    private static final MonetaryCurrency USD = new MonetaryCurrency("USD", 2, 0);
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 28);

    private static MockedStatic<MoneyHelper> moneyHelperMock;

    private final LoanBalanceService service = new LoanBalanceService(mock(CapitalizedIncomeBalanceService.class),
            mock(FlushModeHandler.class));

    @BeforeAll
    static void setUpStatics() {
        moneyHelperMock = mockStatic(MoneyHelper.class);
        moneyHelperMock.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        moneyHelperMock.when(MoneyHelper::getMathContext).thenReturn(new MathContext(12, RoundingMode.HALF_EVEN));
    }

    @AfterAll
    static void tearDownStatics() {
        moneyHelperMock.close();
    }

    @Test
    void totalRecoveredIncludesRecoveryPaymentNotYetSaved() {
        // The summary is refreshed before a new recovery payment is persisted, so the unsaved one must count too.
        LoanTransaction savedRecovery = transaction(true, "100");
        LoanTransaction newRecovery = transaction(true, "50");
        Loan loan = loanWith(savedRecovery, newRecovery);

        Money totalRecovered = service.calculateTotalRecoveredPayments(loan);

        assertThat(totalRecovered.getAmount()).isEqualByComparingTo("150");
    }

    @Test
    void totalRecoveredIgnoresOtherAndReversedTransactions() {
        // isRecoveryRepayment() is false for reversed recovery payments and for every other transaction type.
        LoanTransaction recovery = transaction(true, "25");
        LoanTransaction reversedRecoveryOrRepayment = transaction(false, "40");
        Loan loan = loanWith(recovery, reversedRecoveryOrRepayment);

        Money totalRecovered = service.calculateTotalRecoveredPayments(loan);

        assertThat(totalRecovered.getAmount()).isEqualByComparingTo("25");
    }

    @Test
    void totalRecoveredIsZeroWithoutRecoveryPayments() {
        Loan loan = loanWith();

        Money totalRecovered = service.calculateTotalRecoveredPayments(loan);

        assertThat(totalRecovered.isZero()).isTrue();
    }

    @Test
    void receivableInterestIsZeroWhenInterestWasReceivedBeforeItsAccrual() {
        // The interest was repaid before the accrual job posted it: nothing is left receivable.
        Loan loan = loanWith(repayment("250"), accrual("250"));

        Money receivable = service.getReceivableInterest(loan, TODAY);

        assertThat(receivable.isZero()).isTrue();
    }

    @Test
    void receivableInterestIsTheAccruedInterestNotYetReceived() {
        Loan loan = loanWith(accrual("100"), accrual("50"), repayment("120"));

        Money receivable = service.getReceivableInterest(loan, TODAY);

        assertThat(receivable.getAmount()).isEqualByComparingTo("30");
    }

    @Test
    void receivableInterestIsNeverNegative() {
        Loan loan = loanWith(accrual("40"), repayment("100"));

        Money receivable = service.getReceivableInterest(loan, TODAY);

        assertThat(receivable.isZero()).isTrue();
    }

    @Test
    void receivableInterestLeavesOutTheExcludedTransaction() {
        // Adjusting a waiver: the original is still active while its replacement is built, and must not count.
        LoanTransaction waiverBeingAdjusted = waiver("60");
        Loan loan = loanWith(accrual("100"), waiverBeingAdjusted);

        assertThat(service.getReceivableInterest(loan, TODAY).getAmount()).isEqualByComparingTo("40");
        assertThat(service.getReceivableInterest(loan, TODAY, waiverBeingAdjusted).getAmount()).isEqualByComparingTo("100");
    }

    private static LoanTransaction waiver(String interest) {
        LoanTransaction transaction = interestTransaction(interest);
        when(transaction.isInterestWaiver()).thenReturn(true);
        return transaction;
    }

    private static LoanTransaction accrual(String interest) {
        LoanTransaction transaction = interestTransaction(interest);
        when(transaction.isAccrual()).thenReturn(true);
        return transaction;
    }

    private static LoanTransaction repayment(String interest) {
        LoanTransaction transaction = interestTransaction(interest);
        when(transaction.isRepaymentLikeType()).thenReturn(true);
        return transaction;
    }

    private static LoanTransaction interestTransaction(String interest) {
        // built before stubbing: Money.of calls the statically mocked MoneyHelper
        Money interestPortion = Money.of(USD, new BigDecimal(interest));
        LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.isNotReversed()).thenReturn(true);
        when(transaction.getTransactionDate()).thenReturn(TODAY);
        when(transaction.getInterestPortion(USD)).thenReturn(interestPortion);
        return transaction;
    }

    @Test
    void incomeForOverlappingPeriodProratesInterestByElapsedDays() {
        // 3.00 over 30 days, 10 days elapsed: 1.00, no rounding involved.
        Loan loan = loanWithInstallment(installment(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), "3.00"));

        Money[] income = service.retrieveIncomeForOverlappingPeriod(loan, LocalDate.of(2026, 1, 11));

        assertThat(income[0].getAmount()).isEqualByComparingTo("1.00");
    }

    @Test
    void incomeForOverlappingPeriodRoundsTheExactProratedInterest() {
        // 1.83 over 30 days, 5 days elapsed: 1.83 * 5 / 30 = 0.305 exactly, which is 0.30 with HALF_EVEN.
        Loan loan = loanWithInstallment(installment(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), "1.83"));

        Money[] income = service.retrieveIncomeForOverlappingPeriod(loan, LocalDate.of(2026, 1, 6));

        assertThat(income[0].getAmount()).isEqualByComparingTo("0.30");
    }

    @Test
    void totalPrincipalOutstandingUntilIncludesDueOnOrBeforeAndExcludesAfter() {
        LocalDate targetDate = LocalDate.of(2026, 3, 1);
        LoanRepaymentScheduleInstallment beforeDate = principalInstallment(LocalDate.of(2026, 2, 1), "200");
        LoanRepaymentScheduleInstallment onDate = principalInstallment(targetDate, "300");
        LoanRepaymentScheduleInstallment afterDate = principalInstallment(LocalDate.of(2026, 4, 1), "400");
        Loan loan = loanWithInstallments(beforeDate, onDate, afterDate);

        Money result = service.getTotalPrincipalOutstandingUntil(loan, targetDate);

        assertThat(result.getAmount()).isEqualByComparingTo("500");
        assertThat(result.getCurrencyCode()).isEqualTo(USD.getCode());
    }

    @Test
    void totalPrincipalOutstandingUntilReturnsZeroForEmptyInstallments() {
        Loan loan = loanWithInstallments();

        Money result = service.getTotalPrincipalOutstandingUntil(loan, LocalDate.of(2026, 3, 1));

        assertThat(result.isZero()).isTrue();
        assertThat(result.getCurrencyCode()).isEqualTo(USD.getCode());
    }

    private static Loan loanWithInstallments(LoanRepaymentScheduleInstallment... installments) {
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installments));
        return loan;
    }

    private static LoanRepaymentScheduleInstallment principalInstallment(LocalDate dueDate, String principalOutstanding) {
        Money amount = Money.of(USD, new BigDecimal(principalOutstanding));
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getDueDate()).thenReturn(dueDate);
        when(installment.getPrincipalOutstanding(USD)).thenReturn(amount);
        return installment;
    }

    private static Loan loanWithInstallment(LoanRepaymentScheduleInstallment installment) {
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        return loan;
    }

    private static LoanRepaymentScheduleInstallment installment(LocalDate fromDate, LocalDate dueDate, String interestCharged) {
        Money interest = Money.of(USD, new BigDecimal(interestCharged));
        Money zero = Money.zero(USD);
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(installment.getFromDate()).thenReturn(fromDate);
        when(installment.getDueDate()).thenReturn(dueDate);
        when(installment.getInterestCharged(USD)).thenReturn(interest);
        when(installment.getInterestWaived(USD)).thenReturn(zero);
        when(installment.getInterestPaid(USD)).thenReturn(zero);
        return installment;
    }

    private static Loan loanWith(LoanTransaction... transactions) {
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getLoanTransactions()).thenReturn(List.of(transactions));
        return loan;
    }

    private static LoanTransaction transaction(boolean recoveryRepayment, String amount) {
        Money money = Money.of(USD, new BigDecimal(amount));
        LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.isRecoveryRepayment()).thenReturn(recoveryRepayment);
        when(transaction.getAmount(USD)).thenReturn(money);
        return transaction;
    }
}
