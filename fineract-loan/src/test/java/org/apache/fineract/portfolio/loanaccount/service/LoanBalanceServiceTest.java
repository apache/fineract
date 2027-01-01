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
import org.apache.fineract.portfolio.loanproduct.LoanProductConstants;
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

    @Test
    void totalOverpaymentLeavesOutAnInterestWaiverThatTheAdvancedStrategyPaidOnTheInstallments() {
        // 630.30 is paid on the installments, 5 of it by the interest waiver, and 700 was repaid.
        // Only the repayment is money received, so 700 - (630.30 - 5) = 74.70 is overpaid.
        Loan loan = loanWithInstallmentsPaid(LoanProductConstants.ADVANCED_PAYMENT_ALLOCATION_STRATEGY, "700", "600", "30.30", "0",
                waiverOfAmount("5"));

        Money overpayment = service.calculateTotalOverpayment(loan);

        assertThat(overpayment.getAmount()).isEqualByComparingTo("74.70");
    }

    @Test
    void totalOverpaymentKeepsTheInterestWaiverOutOfThePaidAmountForOtherStrategies() {
        // Other strategies book a waiver as interest waived, not as paid: 600 + 28.30 paid, 2 waived, 700 repaid.
        Loan loan = loanWithInstallmentsPaid("creocore-strategy", "700", "600", "28.30", "2", waiverOfAmount("2"));

        Money overpayment = service.calculateTotalOverpayment(loan);

        assertThat(overpayment.getAmount()).isEqualByComparingTo("71.70");
    }

    @Test
    void totalOverpaymentLeavesOutAnInterestWaiverThatIsWhollyUnused() {
        // 1200 was repaid and it alone pays the 1022.86 on the installments. The waiver of 5 is all overpayment portion
        // and was never received, so 1200 - 1022.86 = 177.14 is overpaid.
        Loan loan = loanWithInstallmentsPaid(LoanProductConstants.ADVANCED_PAYMENT_ALLOCATION_STRATEGY, "1200", "1000", "22.86", "0",
                waiverOfAmount("5", "5"));

        Money overpayment = service.calculateTotalOverpayment(loan);

        assertThat(overpayment.getAmount()).isEqualByComparingTo("177.14");
    }

    @Test
    void totalOverpaymentLeavesOutTheUnusedPartOfAnInterestWaiver() {
        // 3 of the waiver of 5 is used on the installments and 2 is unused: 1200 - (1022.86 - 3) = 180.14 is overpaid.
        Loan loan = loanWithInstallmentsPaid(LoanProductConstants.ADVANCED_PAYMENT_ALLOCATION_STRATEGY, "1200", "1000", "22.86", "0",
                waiverOfAmount("5", "2"));

        Money overpayment = service.calculateTotalOverpayment(loan);

        assertThat(overpayment.getAmount()).isEqualByComparingTo("180.14");
    }

    private static Loan loanWithInstallmentsPaid(String strategyCode, String repaid, String principalPaid, String interestPaid,
            String interestWaived, LoanTransaction... transactions) {
        // built before stubbing: Money.of calls the statically mocked MoneyHelper
        Money totalRepaid = Money.of(USD, new BigDecimal(repaid));
        Money principal = Money.of(USD, new BigDecimal(principalPaid));
        Money interest = Money.of(USD, new BigDecimal(interestPaid));
        Money waived = Money.of(USD, new BigDecimal(interestWaived));
        Money zero = Money.zero(USD);
        LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        when(installment.getPrincipalCompleted(USD)).thenReturn(principal);
        when(installment.getInterestPaid(USD)).thenReturn(interest);
        when(installment.getInterestWaived(USD)).thenReturn(waived);
        when(installment.getFeeChargesPaid(USD)).thenReturn(zero);
        when(installment.getPenaltyChargesPaid(USD)).thenReturn(zero);
        Loan loan = mock(Loan.class);
        when(loan.getCurrency()).thenReturn(USD);
        when(loan.getTransactionProcessingStrategyCode()).thenReturn(strategyCode);
        when(loan.getTotalPaidInRepayments()).thenReturn(totalRepaid);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        when(loan.getLoanTransactions()).thenReturn(List.of(transactions));
        return loan;
    }

    private static LoanTransaction waiverOfAmount(String amount) {
        return waiverOfAmount(amount, "0");
    }

    private static LoanTransaction waiverOfAmount(String amount, String unused) {
        Money waivedAmount = Money.of(USD, new BigDecimal(amount));
        Money overPaymentPortion = Money.of(USD, new BigDecimal(unused));
        LoanTransaction transaction = mock(LoanTransaction.class);
        when(transaction.isInterestWaiver()).thenReturn(true);
        when(transaction.getAmount(USD)).thenReturn(waivedAmount);
        when(transaction.getOverPaymentPortion(USD)).thenReturn(overPaymentPortion);
        return transaction;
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
