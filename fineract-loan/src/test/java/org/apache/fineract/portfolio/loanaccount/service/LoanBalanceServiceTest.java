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
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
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
    void totalPaidInRepaymentsIsZeroWhenNoTransactions() {

        Loan loan = loanWith();

        Money money = service.getTotalPaidInRepayments(loan);

        assertThat(money.getCurrency().getCode()).isEqualTo(USD.getCode());
    }

    @Test
    void totalPaidInRepaymentsSumsActiveRepaymentLikeTransactions() {

        LoanTransaction repayment1 = transaction(false, "100.50", true);
        LoanTransaction repayment2 = transaction(false, "49.50", true);
        Loan loan = loanWith(repayment1, repayment2);

        Money money = service.getTotalPaidInRepayments(loan);

        assertThat(money.getAmount()).isEqualTo("150.00");
    }

    @Test
    void totalPaidInRepaymentsIgnoresReversedRepaymentLikeTransactions() {

        LoanTransaction repayment = transaction(false, "120.00", true);
        LoanTransaction reversedRepayment = transaction(true, "20.00", true);
        Loan loan = loanWith(repayment, reversedRepayment);

        Money money = service.getTotalPaidInRepayments(loan);

        assertThat(money.getAmount()).isEqualTo("120.00");
    }

    @Test
    void totalPaidInRepaymentsIgnoresNonRepaymentLikeTransactions() {
        LoanTransaction transaction1 = transaction(false, "120.00", false);
        LoanTransaction transaction2 = transaction(false, "20.00", false);
        LoanTransaction repayment = transaction(false, "75.00", true);
        Loan loan = loanWith(transaction1, transaction2, repayment);

        Money money = service.getTotalPaidInRepayments(loan);
        assertThat(money.getAmount()).isEqualTo("75.00");
    }

    @Test
    void totalPaidInRepaymentsHandlesMixedTransactions() {
        LoanTransaction repayment1 = transaction(false, "100.00", true);
        LoanTransaction repayment2 = transaction(false, "50.25", true);
        LoanTransaction reversed = transaction(true, "75.00", true);
        LoanTransaction nonRepayment = transaction(false, "75.00", false);
        Loan loan = loanWith(repayment1, repayment2, reversed, nonRepayment);

        Money money = service.getTotalPaidInRepayments(loan);

        assertThat(money.getAmount()).isEqualTo("150.25");
    }

    @Test
    void getTotalPrincipalOutstandingUntil() {

        Loan loan = loanWith();

        Money money = service.getTotalPrincipalOutstandingUntil(loan, TODAY);
        assertThat(money.getCurrency().getCode()).isEqualTo(USD.getCode());
        assertThat(money.getAmount()).isZero();
    }

    @Test
    void totalPrincipalOutstandingUntilIncludesPastAndExactDueDateInstallments() {

        LoanRepaymentScheduleInstallment installment1 = installmentWithPrincipal(TODAY.minusDays(10), BigDecimal.valueOf(100));
        LoanRepaymentScheduleInstallment installment2 = installmentWithPrincipal(TODAY, BigDecimal.valueOf(150.50));
        Loan loan = loanWithInstallment(installment1, installment2);

        Money money = service.getTotalPrincipalOutstandingUntil(loan, TODAY);

        assertThat(money.getAmount()).isEqualTo("250.50");
    }

    @Test
    void totalPrincipalOutstandingUntilExcludesFutureInstallments() {
        LoanRepaymentScheduleInstallment installment1 = installmentWithPrincipal(TODAY.minusDays(10), BigDecimal.valueOf(100));
        LoanRepaymentScheduleInstallment installment2 = installmentWithPrincipal(TODAY, BigDecimal.valueOf(200.50));
        LoanRepaymentScheduleInstallment installment3 = installmentWithPrincipal(TODAY.plusDays(1), BigDecimal.valueOf(150.50));
        Loan loan = loanWithInstallment(installment1, installment2, installment3);

        Money money = service.getTotalPrincipalOutstandingUntil(loan, TODAY);

        assertThat(money.getAmount()).isEqualTo("300.50");
    }

    @Test
    void totalPrincipalOutstandingUntilIsZeroWhenAllInstallmentsAreInFuture() {
        LoanRepaymentScheduleInstallment installment1 = installmentWithPrincipal(TODAY.plusDays(10), BigDecimal.valueOf(100));
        LoanRepaymentScheduleInstallment installment2 = installmentWithPrincipal(TODAY.plusDays(1), BigDecimal.valueOf(150.50));
        Loan loan = loanWithInstallment(installment1, installment2);

        Money money = service.getTotalPrincipalOutstandingUntil(loan, TODAY);

        assertThat(money.getAmount()).isZero();
    }

    @Test
    void totalPrincipalOutstandingUntilHandlesZeroOutstandingOnPaidInstallments() {
        LoanRepaymentScheduleInstallment installment1 = installmentWithPrincipal(TODAY.minusDays(10), BigDecimal.valueOf(0));
        LoanRepaymentScheduleInstallment installment2 = installmentWithPrincipal(TODAY.minusDays(1), BigDecimal.valueOf(150.50));
        Loan loan = loanWithInstallment(installment1, installment2);

        Money money = service.getTotalPrincipalOutstandingUntil(loan, TODAY);

        assertThat(money.getAmount()).isEqualTo("150.50");
    }

    @Test
    void totalInterestOutstandingIsZeroWhenNoInstallments() {
        Loan loan = loanWith();

        Money money = service.getTotalInterestOutstandingOnLoan(loan);

        assertThat(money.getAmount()).isZero();
    }

    @Test
    void totalInterestOutstandingSumsAcrossAllInstallments() {
        LoanRepaymentScheduleInstallment installment1 = installmentWithInterestOutStanding("12.50");
        LoanRepaymentScheduleInstallment installment2 = installmentWithInterestOutStanding("10.25");
        LoanRepaymentScheduleInstallment installment3 = installmentWithInterestOutStanding("7.25");
        Loan loan = loanWithInstallment(installment1, installment2, installment3);

        Money money = service.getTotalInterestOutstandingOnLoan(loan);

        assertThat(money.getAmount()).isEqualTo("30.00");
    }

    @Test
    void totalInterestOutstandingHandlesPaidAndUnpaidInstallments() {
        LoanRepaymentScheduleInstallment installment1 = installmentWithInterestOutStanding("0");
        LoanRepaymentScheduleInstallment installment2 = installmentWithInterestOutStanding("10.25");
        LoanRepaymentScheduleInstallment installment3 = installmentWithInterestOutStanding("0");
        Loan loan = loanWithInstallment(installment1, installment2, installment3);

        Money money = service.getTotalInterestOutstandingOnLoan(loan);

        assertThat(money.getAmount()).isEqualTo("10.25");
    }

    @Test
    void totalInterestOutstandingIsZeroWhenAllInstallmentsPaid() {
        LoanRepaymentScheduleInstallment installment1 = installmentWithInterestOutStanding("0");
        LoanRepaymentScheduleInstallment installment2 = installmentWithInterestOutStanding("0");
        Loan loan = loanWithInstallment(installment1, installment2);

        Money money = service.getTotalInterestOutstandingOnLoan(loan);

        assertThat(money.getAmount()).isZero();
    }

    @Test
    void disbursedAmountSumsActualDisbursedTranchesAndIgnoresUndisbursed() {
        LoanDisbursementDetails disbursementDetails1 = disbursementDetails(TODAY, BigDecimal.valueOf(200));
        LoanDisbursementDetails disbursementDetails2 = disbursementDetails(null, BigDecimal.valueOf(150));
        LoanDisbursementDetails disbursementDetails3 = disbursementDetails(TODAY, BigDecimal.valueOf(75));
        Loan loan = withDisbursementDetails(disbursementDetails1, disbursementDetails2, disbursementDetails3);

        BigDecimal money = service.getDisbursedAmount(loan);

        assertThat(money).isEqualTo(BigDecimal.valueOf(275));
    }

    @Test
    void disbursedAmountReturnsZeroWhenNoTranchesDisbursed() {
        LoanDisbursementDetails disbursementDetails = disbursementDetails(null, BigDecimal.valueOf(200));
        Loan loan = withDisbursementDetails(disbursementDetails);

        BigDecimal money = service.getDisbursedAmount(loan);

        assertThat(money).isZero();
    }

    @Test
    void disbursedAmountReturnNetDisbursementAmountForNonMultiLoan() {
        Loan loan = withNonMultiDisbursement(TODAY, BigDecimal.valueOf(235));

        BigDecimal money = service.getDisbursedAmount(loan);

        assertThat(money).isEqualTo(BigDecimal.valueOf(235));
    }

    @Test
    void disbursedAmountReturnZeroForNonMultiLoan() {
        Loan loan = withNonMultiDisbursement(null, BigDecimal.valueOf(235));

        BigDecimal money = service.getDisbursedAmount(loan);

        assertThat(money).isZero();
    }

    private static Loan loanWithInstallment(LoanRepaymentScheduleInstallment... installments) {
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installments));
        return loan;
    }

    private static LoanRepaymentScheduleInstallment installment(LocalDate fromDate, LocalDate dueDate, String interestCharged) {
        Money interest = Money.of(USD, new BigDecimal(interestCharged));
        LoanRepaymentScheduleInstallment installment = getInstallment(fromDate, dueDate);
        when(installment.getInterestCharged(USD)).thenReturn(interest);
        return installment;
    }

    private static LoanRepaymentScheduleInstallment installmentWithInterestOutStanding(String interestCharged) {
        Money interest = Money.of(USD, new BigDecimal(interestCharged));
        LoanRepaymentScheduleInstallment installment = getInstallment(TODAY, TODAY);
        when(installment.getInterestOutstanding(USD)).thenReturn(interest);
        return installment;
    }

    private static LoanRepaymentScheduleInstallment getInstallment(LocalDate fromDate, LocalDate dueDate) {
        Money zero = Money.zero(USD);
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getInstallmentNumber()).thenReturn(1);
        when(installment.getFromDate()).thenReturn(fromDate);
        when(installment.getDueDate()).thenReturn(dueDate);
        when(installment.getInterestWaived(USD)).thenReturn(zero);
        when(installment.getInterestPaid(USD)).thenReturn(zero);
        return installment;
    }

    private static LoanRepaymentScheduleInstallment installmentWithPrincipal(LocalDate dueDate, BigDecimal principal) {
        Money existingPrincipal = Money.of(USD, principal);
        LoanRepaymentScheduleInstallment installment = getInstallment(TODAY, dueDate);
        when(installment.getPrincipalOutstanding(USD)).thenReturn(existingPrincipal);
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

    private static LoanTransaction transaction(boolean reversed, String amount, boolean isRepaymentLikeType) {
        Money money = Money.of(USD, new BigDecimal(amount));
        LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.isReversed()).thenReturn(reversed);
        when(transaction.getAmount(USD)).thenReturn(money);
        when(transaction.isRepaymentLikeType()).thenReturn(isRepaymentLikeType);
        return transaction;
    }

    private static LoanDisbursementDetails disbursementDetails(LocalDate actualDisbursementDate, BigDecimal principal) {
        LoanDisbursementDetails loanDisbursementDetails = mock(LoanDisbursementDetails.class);
        when(loanDisbursementDetails.actualDisbursementDate()).thenReturn(actualDisbursementDate);
        when(loanDisbursementDetails.getPrincipal()).thenReturn(principal);
        return loanDisbursementDetails;
    }

    private static Loan withDisbursementDetails(LoanDisbursementDetails... disbursements) {
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getDisbursementDetails()).thenReturn(List.of(disbursements));
        when(loan.isMultiDisburmentLoan()).thenReturn(true);
        return loan;
    }

    private static Loan withNonMultiDisbursement(LocalDate actualDisbursementDate, BigDecimal amount) {
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getNetDisbursalAmount()).thenReturn(amount);
        when(loan.isMultiDisburmentLoan()).thenReturn(false);
        when(loan.getActualDisbursementDate()).thenReturn(actualDisbursementDate);
        return loan;
    }
}
