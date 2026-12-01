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
package org.apache.fineract.portfolio.loanaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanForeclosureNonAmortizedFeeHelperTest {

    private static final LocalDate FORECLOSURE = LocalDate.of(2026, 3, 15);
    private static final MonetaryCurrency EUR = new MonetaryCurrency("EUR", 2, null);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        MoneyHelper.initializeTenantRoundingMode("default", 6);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void amortizedFeesIncludedInForeclosureDetailKeepsProgressiveCurrentInstallmentSlice() {
        final LoanRepaymentScheduleInstallment current = installment(LocalDate.of(2026, 4, 1), 2);
        final LoanRepaymentScheduleInstallment future = installment(LocalDate.of(2026, 5, 1), 3);
        final LoanInstallmentCharge currentSlice = slice(current, money("5.00"));
        final LoanInstallmentCharge futureSlice = slice(future, money("5.00"));

        final LoanCharge amortizedSdd = feeCharge(true, false);
        when(amortizedSdd.getDueLocalDate()).thenReturn(LocalDate.of(2026, 1, 15));
        when(amortizedSdd.getAmountOutstanding(EUR)).thenReturn(money("10.00"));

        final LoanCharge amortizedInstallmentFee = feeCharge(true, true);
        lenient().when(amortizedInstallmentFee.getDueLocalDate()).thenReturn(null);
        when(amortizedInstallmentFee.installmentCharges()).thenReturn(Set.of(currentSlice, futureSlice));

        final Loan loan = mock(Loan.class);
        when(loan.isProgressiveSchedule()).thenReturn(true);
        when(loan.getRelatedRepaymentScheduleInstallment(FORECLOSURE)).thenReturn(current);
        when(loan.getActiveCharges()).thenReturn(new HashSet<>(List.of(amortizedSdd, amortizedInstallmentFee)));

        final Money included = LoanForeclosureNonAmortizedFeeHelper.amortizedFeesIncludedInForeclosureDetail(loan, FORECLOSURE, EUR);

        // SDD 10 + current installment slice 5; future true installment-fee slice dropped.
        assertThat(included.getAmount()).isEqualByComparingTo("15.00");
    }

    @Test
    void nonAmortizedFeePortionIgnoresAmortizedPaidByOnRepayment() {
        final LoanCharge amortized = mock(LoanCharge.class);
        when(amortized.isFeeCharge()).thenReturn(true);
        when(amortized.isAmortized()).thenReturn(true);
        final LoanTransaction repayment = mock(LoanTransaction.class);
        when(repayment.getFeeChargesPortion(EUR)).thenReturn(money("10.00"));
        final LoanChargePaidBy paidBy = mock(LoanChargePaidBy.class);
        when(paidBy.getLoanCharge()).thenReturn(amortized);
        when(paidBy.getAmount()).thenReturn(new BigDecimal("10.00"));
        when(repayment.getLoanChargesPaid()).thenReturn(Set.of(paidBy));

        assertThat(LoanForeclosureNonAmortizedFeeHelper.nonAmortizedFeePortion(repayment, EUR).isZero()).isTrue();
    }

    @Test
    void foreclosureAccrualPaidByAmountSkipsAmortizedAndNetsAlreadyAccrued() {
        final LoanCharge amortized = feeCharge(true, false);
        lenient().when(amortized.getDueLocalDate()).thenReturn(LocalDate.of(2026, 1, 1));
        lenient().when(amortized.getAmountOutstanding(EUR)).thenReturn(money("10.00"));

        final LoanCharge snooze = feeCharge(false, false);
        when(snooze.getDueLocalDate()).thenReturn(LocalDate.of(2026, 1, 1));
        when(snooze.getAmountOutstanding(EUR)).thenReturn(money("10.00"));
        when(snooze.getAmountPaid(EUR)).thenReturn(money("0.00"));

        final LoanTransaction priorAccrual = mock(LoanTransaction.class);
        when(priorAccrual.isReversed()).thenReturn(false);
        when(priorAccrual.getTransactionDate()).thenReturn(LocalDate.of(2026, 1, 2));
        when(priorAccrual.getTypeOf()).thenReturn(LoanTransactionType.ACCRUAL);
        final LoanChargePaidBy accrualPaidBy = mock(LoanChargePaidBy.class);
        when(accrualPaidBy.getLoanCharge()).thenReturn(snooze);
        when(accrualPaidBy.getAmount()).thenReturn(new BigDecimal("10.00"));
        when(priorAccrual.getLoanChargesPaid()).thenReturn(Set.of(accrualPaidBy));

        final Loan loan = mock(Loan.class);
        when(loan.isProgressiveSchedule()).thenReturn(true);
        when(loan.getRelatedRepaymentScheduleInstallment(FORECLOSURE)).thenReturn(null);
        when(loan.getLoanTransactions()).thenReturn(List.of(priorAccrual));

        assertThat(LoanForeclosureNonAmortizedFeeHelper.foreclosureAccrualPaidByAmount(loan, amortized, FORECLOSURE, EUR).isZero())
                .isTrue();
        assertThat(LoanForeclosureNonAmortizedFeeHelper.foreclosureAccrualPaidByAmount(loan, snooze, FORECLOSURE, EUR).isZero()).isTrue();
    }

    @Test
    void foreclosureAccrualPaidByAmountIncludesProgressiveCurrentInstallmentFeeSlice() {
        final LoanRepaymentScheduleInstallment current = installment(LocalDate.of(2026, 4, 1), 2);
        final LoanRepaymentScheduleInstallment future = installment(LocalDate.of(2026, 5, 1), 3);
        final LoanInstallmentCharge currentSlice = slice(current, money("10.00"));
        final LoanInstallmentCharge futureSlice = slice(future, money("10.00"));

        final LoanCharge installmentFee = feeCharge(false, true);
        lenient().when(installmentFee.getDueLocalDate()).thenReturn(null);
        when(installmentFee.getAmountPaid(EUR)).thenReturn(money("0.00"));
        when(installmentFee.installmentCharges()).thenReturn(Set.of(currentSlice, futureSlice));

        final Loan loan = mock(Loan.class);
        when(loan.isProgressiveSchedule()).thenReturn(true);
        when(loan.getRelatedRepaymentScheduleInstallment(FORECLOSURE)).thenReturn(current);
        when(loan.getLoanTransactions()).thenReturn(List.of());

        final Money paidBy = LoanForeclosureNonAmortizedFeeHelper.foreclosureAccrualPaidByAmount(loan, installmentFee, FORECLOSURE, EUR);

        assertThat(paidBy.getAmount()).isEqualByComparingTo("10.00");
    }

    @Test
    void cumulativeForeclosureAccrualPaidByExcludesCurrentAndFutureInstallmentFeeSlices() {
        final LoanRepaymentScheduleInstallment past = installment(LocalDate.of(2026, 2, 1), 1);
        final LoanRepaymentScheduleInstallment current = installment(LocalDate.of(2026, 4, 1), 2);
        final LoanInstallmentCharge pastSlice = slice(past, money("5.00"));
        final LoanInstallmentCharge currentSlice = slice(current, money("5.00"));

        final LoanCharge installmentFee = feeCharge(false, true);
        lenient().when(installmentFee.getDueLocalDate()).thenReturn(null);
        when(installmentFee.getAmountPaid(EUR)).thenReturn(money("0.00"));
        when(installmentFee.installmentCharges()).thenReturn(Set.of(pastSlice, currentSlice));

        final Loan loan = mock(Loan.class);
        when(loan.isProgressiveSchedule()).thenReturn(false);
        when(loan.getRelatedRepaymentScheduleInstallment(FORECLOSURE)).thenReturn(current);
        when(loan.getLoanTransactions()).thenReturn(List.of());

        final Money paidBy = LoanForeclosureNonAmortizedFeeHelper.foreclosureAccrualPaidByAmount(loan, installmentFee, FORECLOSURE, EUR);

        assertThat(paidBy.getAmount()).isEqualByComparingTo("5.00");
    }

    private static Money money(final String amount) {
        return Money.of(EUR, new BigDecimal(amount));
    }

    private static LoanCharge feeCharge(final boolean amortized, final boolean installmentFee) {
        final LoanCharge charge = mock(LoanCharge.class);
        when(charge.isAmortized()).thenReturn(amortized);
        lenient().when(charge.isFeeCharge()).thenReturn(true);
        lenient().when(charge.isActive()).thenReturn(true);
        lenient().when(charge.isPenaltyCharge()).thenReturn(false);
        lenient().when(charge.isInstalmentFee()).thenReturn(installmentFee);
        lenient().when(charge.isTrancheDisbursementCharge()).thenReturn(false);
        lenient().when(charge.isDownPaymentFeeAwaitingDisbursement()).thenReturn(false);
        lenient().when(charge.installmentCharges()).thenReturn(Set.of());
        return charge;
    }

    private static LoanInstallmentCharge slice(final LoanRepaymentScheduleInstallment installment, final Money outstanding) {
        final LoanInstallmentCharge installmentCharge = mock(LoanInstallmentCharge.class);
        lenient().when(installmentCharge.getRepaymentInstallment()).thenReturn(installment);
        lenient().when(installmentCharge.getAmountOutstanding(EUR)).thenReturn(outstanding);
        return installmentCharge;
    }

    private static LoanRepaymentScheduleInstallment installment(final LocalDate dueDate, final int number) {
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        lenient().when(installment.getDueDate()).thenReturn(dueDate);
        lenient().when(installment.getInstallmentNumber()).thenReturn(number);
        return installment;
    }
}
