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
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanAmortizedChargeAccrualHelperTest {

    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate DUE = LocalDate.of(2026, 2, 1);
    private static MockedStatic<MoneyHelper> moneyHelperMock;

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
    void feeChargesForAccrualActivitySubtractsAmortizedSpecifiedDueDateFee() {
        final LoanCharge amortized = charge(true, "10");
        final LoanCharge plain = charge(false, "7");
        final LoanRepaymentScheduleInstallment installment = installment(1, "17");
        final Loan loan = loanWithCharges(List.of(amortized, plain), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment))
                .isEqualByComparingTo(new BigDecimal("7"));
    }

    @Test
    void feeChargesPaidForAccrualActivitySubtractsWhatWasPaidOnAmortizedFees() {
        final LoanCharge amortized = charge(true, "10");
        when(amortized.getAmountPaid()).thenReturn(new BigDecimal("10"));
        final LoanCharge plain = charge(false, "7");
        final LoanRepaymentScheduleInstallment installment = installment(1, "17");
        when(installment.getFeeChargesPaid()).thenReturn(new BigDecimal("13"));
        final Loan loan = loanWithCharges(List.of(amortized, plain), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesPaidForAccrualActivity(loan, installment))
                .isEqualByComparingTo(new BigDecimal("3"));
    }

    @Test
    void feeChargesPaidForAccrualActivitySubtractsWhatWasPaidOnAmortizedInstallmentCharges() {
        final LoanCharge amortized = charge(true, "10");
        final LoanCharge plain = charge(false, "5");
        final LoanRepaymentScheduleInstallment installment = installment(1, "15");
        when(installment.getFeeChargesPaid()).thenReturn(new BigDecimal("9"));
        final LoanInstallmentCharge installmentCharge = slice("10", installment);
        when(installmentCharge.getAmountPaid()).thenReturn(new BigDecimal("4"));
        lenient().when(amortized.installmentCharges()).thenReturn(Set.of(installmentCharge));
        final Loan loan = loanWithCharges(List.of(amortized, plain), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesPaidForAccrualActivity(loan, installment))
                .isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    void feeChargesPaidForAccrualActivityIsTheFeePaidWhenNoAmortizedFees() {
        final LoanCharge plain = charge(false, "12");
        final LoanRepaymentScheduleInstallment installment = installment(1, "12");
        when(installment.getFeeChargesPaid()).thenReturn(new BigDecimal("5"));
        final Loan loan = loanWithCharges(List.of(plain), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesPaidForAccrualActivity(loan, installment))
                .isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    void feeChargesForAccrualActivityUnchangedWhenNoAmortizedFees() {
        final LoanCharge plain = charge(false, "12");
        final LoanRepaymentScheduleInstallment installment = installment(1, "12");
        final Loan loan = loanWithCharges(List.of(plain), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment))
                .isEqualByComparingTo(new BigDecimal("12"));
    }

    @Test
    void feeChargesForAccrualActivityKeepsScheduleFeeWhenLoanHasNoActiveCharges() {
        final LoanRepaymentScheduleInstallment installment = installment(1, "10");
        final Loan loan = loanWithCharges(List.of(), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment))
                .isEqualByComparingTo(new BigDecimal("10"));
    }

    @Test
    void feeChargesForAccrualActivityPrefersInstallmentChargeAmount() {
        final LoanCharge amortized = charge(true, "10");
        final LoanRepaymentScheduleInstallment installment = installment(1, "10");
        final LoanInstallmentCharge installmentCharge = slice("10", installment);
        lenient().when(amortized.installmentCharges()).thenReturn(Set.of(installmentCharge));
        final Loan loan = loanWithCharges(List.of(amortized), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void feeChargesForAccrualActivitySubtractsOnlyUnallocatedRemainderAfterPartialPaymentAndReAge() {
        // Amortized fee 10, paid 4 before re-age: re-age spreads outstanding 6 into later installment charges; paid 4
        // stays on the truncated period that ends when re-aged slices start. A non-amortized fee 10 on the same
        // installment must remain fully visible for accrual activity.
        final LoanCharge amortized = charge(true, "10");
        final LoanRepaymentScheduleInstallment sliceInstallment = installment(2, "6");
        when(sliceInstallment.getFromDate()).thenReturn(DUE);
        final LoanInstallmentCharge reAgedSlice = slice("6", sliceInstallment);
        when(amortized.installmentCharges()).thenReturn(Set.of(reAgedSlice));

        final LoanCharge plain = charge(false, "10");
        final LoanRepaymentScheduleInstallment truncatedPeriod = installment(1, "14");
        final Loan loan = loanWithCharges(List.of(amortized, plain), List.of(truncatedPeriod, sliceInstallment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, truncatedPeriod))
                .isEqualByComparingTo(new BigDecimal("10"));
    }

    @Test
    void feeChargesForAccrualActivityIsZeroWhenOnlyAmortizedFeesRemainAfterPennySplit() {
        // Two amortized 10 fees re-aged across three installments: schedule may show 6.67 while slices sum to 6.66.
        final LoanCharge first = charge(true, "10");
        final LoanCharge second = charge(true, "10");
        final LoanRepaymentScheduleInstallment installment = installment(1, "6.67");
        final LoanInstallmentCharge firstSlice = slice("3.33", installment);
        final LoanInstallmentCharge secondSlice = slice("3.33", installment);
        lenient().when(first.installmentCharges()).thenReturn(Set.of(firstSlice));
        lenient().when(second.installmentCharges()).thenReturn(Set.of(secondSlice));
        final Loan loan = loanWithCharges(List.of(first, second), List.of(installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void feeChargesForAccrualActivitySubtractsEveryAmortizedSliceOnAnAcceleratedInstallment() {
        // Foreclosure of a re-aged loan carries the slices of the removed installments onto the accelerated one: it
        // holds three slices of each 10 fee and the schedule fee 20. Only the non-amortized 10 is left for accrual
        // activity.
        final LoanCharge amortized = charge(true, "10");
        final LoanCharge plain = charge(false, "10");
        final LoanRepaymentScheduleInstallment installment = installment(2, "20");
        final Set<LoanInstallmentCharge> amortizedSlices = new HashSet<>(
                List.of(slice("3.33", installment), slice("3.33", installment), slice("3.34", installment)));
        final Set<LoanInstallmentCharge> plainSlices = new HashSet<>(
                List.of(slice("3.34", installment), slice("3.33", installment), slice("3.33", installment)));
        when(amortized.installmentCharges()).thenReturn(amortizedSlices);
        when(plain.installmentCharges()).thenReturn(plainSlices);
        final Loan loan = loanWithCharges(List.of(amortized, plain), List.of(installment(1, "0"), installment));

        assertThat(LoanAmortizedChargeAccrualHelper.feeChargesForAccrualActivity(loan, installment))
                .isEqualByComparingTo(new BigDecimal("10"));
    }

    private static LoanInstallmentCharge slice(final String amount, final LoanRepaymentScheduleInstallment installment) {
        final LoanInstallmentCharge slice = mock(LoanInstallmentCharge.class);
        lenient().when(slice.getAmount()).thenReturn(new BigDecimal(amount));
        lenient().when(slice.getRepaymentInstallment()).thenReturn(installment);
        return slice;
    }

    private static Loan loanWithCharges(final Collection<LoanCharge> charges, final List<LoanRepaymentScheduleInstallment> installments) {
        final Loan loan = mock(Loan.class);
        final Set<LoanCharge> activeCharges = new HashSet<>(charges);
        when(loan.getActiveCharges()).thenReturn(activeCharges);
        lenient().when(loan.getRepaymentScheduleInstallments()).thenReturn(installments);
        return loan;
    }

    private static LoanRepaymentScheduleInstallment installment(final int number, final String feeCharged) {
        final LoanRepaymentScheduleInstallment installment = mock(LoanRepaymentScheduleInstallment.class);
        lenient().when(installment.getInstallmentNumber()).thenReturn(number);
        lenient().when(installment.getFromDate()).thenReturn(FROM);
        lenient().when(installment.getDueDate()).thenReturn(DUE);
        lenient().when(installment.getFeeChargesCharged()).thenReturn(new BigDecimal(feeCharged));
        return installment;
    }

    private static LoanCharge charge(final boolean amortized, final String amount) {
        final LoanCharge charge = mock(LoanCharge.class);
        when(charge.isAmortized()).thenReturn(amortized);
        lenient().when(charge.isFeeCharge()).thenReturn(true);
        lenient().when(charge.isDueAtDisbursementOrDownPayment()).thenReturn(false);
        lenient().when(charge.getAmount()).thenReturn(new BigDecimal(amount));
        lenient().when(charge.isDueInPeriod(FROM, DUE, true)).thenReturn(true);
        lenient().when(charge.installmentCharges()).thenReturn(Set.of());
        return charge;
    }
}
