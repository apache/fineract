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
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleModelPeriod;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.MockedStatic;

class LoanRepaymentScheduleInstallmentTest {

    private static final int SCALE = 6;
    private static final int PRECISION = 19;
    private static final MockedStatic<MoneyHelper> MONEY_HELPER = mockStatic(MoneyHelper.class);
    private static final MathContext MATH_CONTEXT = new MathContext(PRECISION, RoundingMode.HALF_EVEN);

    private LoanRepaymentScheduleInstallment installment;

    @BeforeAll
    static void init() {
        MONEY_HELPER.when(MoneyHelper::getRoundingMode).thenReturn(RoundingMode.HALF_EVEN);
        MONEY_HELPER.when(MoneyHelper::getMathContext).thenReturn(MATH_CONTEXT);
    }

    @BeforeEach
    void setUp() {
        final Loan loan = mock(Loan.class);
        installment = new LoanRepaymentScheduleInstallment(loan, 1, LocalDate.now(ZoneId.systemDefault()),
                LocalDate.now(ZoneId.systemDefault()).plusMonths(1), BigDecimal.valueOf(1000), BigDecimal.valueOf(100),
                BigDecimal.valueOf(50), BigDecimal.valueOf(25), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false,
                false, false);
    }

    @Test
    void shouldReverseAdvanceTotalWhenPenaltyPaymentIsUnpaid() {
        final MonetaryCurrency currency = new MonetaryCurrency("USD", 2, null);
        final LocalDate earlyPaymentDate = installment.getDueDate().minusDays(1);
        final Money amount = Money.of(currency, BigDecimal.TEN);

        // Pay penalty before the due date.
        final Money paid = installment.payPenaltyChargesComponent(earlyPaymentDate, amount);

        assertThat(paid.getAmount()).isEqualByComparingTo(amount.getAmount());
        assertThat(installment.getTotalPaidInAdvance(currency).getAmount()).isEqualByComparingTo(BigDecimal.TEN);

        // Reverse the penalty payment.
        final Money unpaid = installment.unpayPenaltyChargesComponent(earlyPaymentDate, amount);

        assertThat(unpaid.getAmount()).isEqualByComparingTo(amount.getAmount());

        // Advance total should return to zero.
        assertThat(installment.getTotalPaidInAdvance(currency).getAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void shouldReverseLateTotalWhenPenaltyPaymentIsUnpaid() {
        final MonetaryCurrency currency = new MonetaryCurrency("USD", 2, null);
        final LocalDate latePaymentDate = installment.getDueDate().plusDays(1);
        final Money amount = Money.of(currency, BigDecimal.TEN);

        final Money paid = installment.payPenaltyChargesComponent(latePaymentDate, amount);

        assertThat(paid.getAmount()).isEqualByComparingTo(amount.getAmount());
        assertThat(installment.getTotalPaidLate()).isEqualByComparingTo(BigDecimal.TEN);

        final Money unpaid = installment.unpayPenaltyChargesComponent(latePaymentDate, amount);

        assertThat(unpaid.getAmount()).isEqualByComparingTo(amount.getAmount());
        assertThat(installment.getTotalPaidLate()).isNull();
    }

    @AfterAll
    static void tearDown() {
        MONEY_HELPER.close();
    }

    @Test
    void testPrincipalSetters() {
        testBigDecimalSetter(installment::setPrincipal, installment::getPrincipal);
    }

    @Test
    void testPrincipalCompletedSetters() {
        testBigDecimalSetter(installment::setPrincipalCompleted, installment::getPrincipalCompleted);
    }

    @Test
    void testPrincipalWrittenOffSetters() {
        testBigDecimalSetter(installment::setPrincipalWrittenOff, installment::getPrincipalWrittenOff);
    }

    @Test
    void testInterestChargedSetters() {
        testBigDecimalSetter(installment::setInterestCharged, installment::getInterestCharged);
    }

    @Test
    void testInterestPaidSetters() {
        testBigDecimalSetter(installment::setInterestPaid, installment::getInterestPaid);
    }

    @Test
    void testInterestWaivedSetters() {
        testBigDecimalSetter(installment::setInterestWaived, installment::getInterestWaived);
    }

    @Test
    void testInterestWrittenOffSetters() {
        testBigDecimalSetter(installment::setInterestWrittenOff, installment::getInterestWrittenOff);
    }

    @Test
    void testInterestAccruedSetters() {
        testBigDecimalSetter(installment::setInterestAccrued, installment::getInterestAccrued);
    }

    @Test
    void testRescheduleInterestPortionSetters() {
        testBigDecimalSetter(installment::setRescheduleInterestPortion, installment::getRescheduleInterestPortion);
    }

    @Test
    void testFeeChargesChargedSetters() {
        testBigDecimalSetter(installment::setFeeChargesCharged, installment::getFeeChargesCharged);
    }

    @Test
    void testFeeChargesPaidSetters() {
        testBigDecimalSetter(installment::setFeeChargesPaid, installment::getFeeChargesPaid);
    }

    @Test
    void testFeeChargesWrittenOffSetters() {
        testBigDecimalSetter(installment::setFeeChargesWrittenOff, installment::getFeeChargesWrittenOff);
    }

    @Test
    void testFeeChargesWaivedSetters() {
        testBigDecimalSetter(installment::setFeeChargesWaived, installment::getFeeChargesWaived);
    }

    @Test
    void testFeeAccruedSetters() {
        testBigDecimalSetter(installment::setFeeAccrued, installment::getFeeAccrued);
    }

    @Test
    void testPenaltyChargesSetters() {
        testBigDecimalSetter(installment::setPenaltyCharges, installment::getPenaltyCharges);
    }

    @Test
    void testPenaltyChargesPaidSetters() {
        testBigDecimalSetter(installment::setPenaltyChargesPaid, installment::getPenaltyChargesPaid);
    }

    @Test
    void testPenaltyChargesWrittenOffSetters() {
        testBigDecimalSetter(installment::setPenaltyChargesWrittenOff, installment::getPenaltyChargesWrittenOff);
    }

    @Test
    void testPenaltyChargesWaivedSetters() {
        testBigDecimalSetter(installment::setPenaltyChargesWaived, installment::getPenaltyChargesWaived);
    }

    @Test
    void testPenaltyAccruedSetters() {
        testBigDecimalSetter(installment::setPenaltyAccrued, installment::getPenaltyAccrued);
    }

    @Test
    void testTotalPaidInAdvanceSetters() {
        testBigDecimalSetter(installment::setTotalPaidInAdvance, installment::getTotalPaidInAdvance);
    }

    @Test
    void testTotalPaidLateSetters() {
        testBigDecimalSetter(installment::setTotalPaidLate, installment::getTotalPaidLate);
    }

    @Test
    void testCreditedAmountsSetters() {
        testBigDecimalSetter(installment::setCreditedPrincipal, installment::getCreditedPrincipal);
        testBigDecimalSetter(installment::setCreditedInterest, installment::getCreditedInterest);
        testBigDecimalSetter(installment::setCreditedFee, installment::getCreditedFee);
        testBigDecimalSetter(installment::setCreditedPenalty, installment::getCreditedPenalty);
    }

    @Test
    void testPrecisionAndScale() {
        final BigDecimal value = new BigDecimal("123456789.123456789");

        // Test that value is properly scaled
        installment.setPrincipal(value);
        assertEquals(SCALE, installment.getPrincipal().scale());

        // Test that value is properly rounded
        final BigDecimal expected = new BigDecimal("123456789.123457");
        assertEquals(expected, installment.getPrincipal());
    }

    @Test
    void removeInstallmentChargesRemovesThemFromTheirLoanChargeToo() {
        final Set<LoanInstallmentCharge> installmentChargesOfLoanCharge = new HashSet<>();
        final LoanCharge loanCharge = loanChargeHolding(installmentChargesOfLoanCharge);
        final LoanInstallmentCharge installmentCharge = addInstallmentCharge(installment, loanCharge, BigDecimal.TEN);
        final LoanInstallmentCharge installmentChargeOfOtherInstallment = addInstallmentCharge(otherInstallment(), loanCharge,
                BigDecimal.ONE);

        installment.removeInstallmentCharges();

        assertThat(installment.getInstallmentCharges()).isEmpty();
        assertThat(installmentChargesOfLoanCharge).containsExactly(installmentChargeOfOtherInstallment).doesNotContain(installmentCharge);
    }

    @Test
    void copyFromSchedulePeriodLeavesTheInstallmentChargesToTheirLoanCharge() {
        final Set<LoanInstallmentCharge> installmentChargesOfLoanCharge = new HashSet<>();
        final LoanCharge loanCharge = loanChargeHolding(installmentChargesOfLoanCharge);
        final LoanInstallmentCharge installmentCharge = addInstallmentCharge(installment, loanCharge, BigDecimal.TEN);

        installment.copyFrom(mock(LoanScheduleModelPeriod.class));

        // The loan charge recalculation replaces these installment charges, and a waived loan charge, which is not
        // recalculated, keeps them so that the replay keeps the waiver.
        assertThat(installment.getInstallmentCharges()).isEmpty();
        assertThat(installmentChargesOfLoanCharge).containsExactly(installmentCharge);
    }

    @Test
    void copyFromSchedulePeriodRemovesTheInstallmentChargesOfReAgedInstallmentFromTheirLoanCharge() {
        final Set<LoanInstallmentCharge> installmentChargesOfLoanCharge = new HashSet<>();
        final LoanCharge loanCharge = loanChargeHolding(installmentChargesOfLoanCharge);
        addInstallmentCharge(installment, loanCharge, BigDecimal.TEN);
        installment.setReAged(true);

        installment.copyFrom(mock(LoanScheduleModelPeriod.class));

        assertThat(installment.getInstallmentCharges()).isEmpty();
        assertThat(installmentChargesOfLoanCharge).isEmpty();
    }

    @Test
    void copyFromSchedulePeriodRemovesTheInstallmentChargesOfAdditionalInstallmentFromTheirLoanCharge() {
        final Set<LoanInstallmentCharge> installmentChargesOfLoanCharge = new HashSet<>();
        final LoanCharge loanCharge = loanChargeHolding(installmentChargesOfLoanCharge);
        addInstallmentCharge(installment, loanCharge, BigDecimal.TEN);
        installment.setAdditional(true);

        installment.copyFrom(mock(LoanScheduleModelPeriod.class));

        assertThat(installment.getInstallmentCharges()).isEmpty();
        assertThat(installmentChargesOfLoanCharge).isEmpty();
    }

    @Test
    void copyFromInstallmentRemovesTheReplacedInstallmentChargesFromTheirLoanCharge() {
        final Set<LoanInstallmentCharge> installmentChargesOfLoanCharge = new HashSet<>();
        final LoanCharge loanCharge = loanChargeHolding(installmentChargesOfLoanCharge);
        final LoanInstallmentCharge replaced = addInstallmentCharge(installment, loanCharge, BigDecimal.TEN);
        final LoanInstallmentCharge installmentChargeOfOtherInstallment = addInstallmentCharge(otherInstallment(), loanCharge,
                BigDecimal.ONE);
        final LoanRepaymentScheduleInstallment source = otherInstallment();
        final LoanInstallmentCharge replacement = addInstallmentCharge(source, loanCharge, BigDecimal.TWO);

        installment.copyFrom(source);

        assertThat(installment.getInstallmentCharges()).containsExactly(replacement);
        assertThat(installmentChargesOfLoanCharge).containsExactlyInAnyOrder(installmentChargeOfOtherInstallment, replacement)
                .doesNotContain(replaced);
    }

    private static LoanCharge loanChargeHolding(final Set<LoanInstallmentCharge> installmentCharges) {
        final LoanCharge loanCharge = mock(LoanCharge.class);
        when(loanCharge.getLoanInstallmentCharge()).thenReturn(installmentCharges);
        return loanCharge;
    }

    private static LoanInstallmentCharge addInstallmentCharge(final LoanRepaymentScheduleInstallment installment,
            final LoanCharge loanCharge, final BigDecimal amount) {
        final LoanInstallmentCharge installmentCharge = new LoanInstallmentCharge(amount, loanCharge, installment);
        installment.getInstallmentCharges().add(installmentCharge);
        loanCharge.getLoanInstallmentCharge().add(installmentCharge);
        return installmentCharge;
    }

    private static LoanRepaymentScheduleInstallment otherInstallment() {
        return new LoanRepaymentScheduleInstallment(mock(Loan.class), 2, LocalDate.now(ZoneId.systemDefault()).plusMonths(1),
                LocalDate.now(ZoneId.systemDefault()).plusMonths(2), BigDecimal.valueOf(1000), BigDecimal.valueOf(100), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, false, false);
    }

    // Dividing first rounds the quotient to 19 digits: 14 of 28 days of 10.21 give 5.105000000000000001, which
    // rounds to 5.11 instead of 5.10, and 10.23 gives 5.114999999999999999, which rounds to 5.11 instead of 5.12
    @ParameterizedTest
    @CsvSource({ "10.21, 5.10", "10.23, 5.12" })
    void testInterestChargedProratedTillRoundsTheExactProration(final String interest, final String expected) {
        final MonetaryCurrency currency = new MonetaryCurrency("USD", 2, null);
        final LocalDate fromDate = LocalDate.of(2026, 1, 1);
        final LoanRepaymentScheduleInstallment installment = new LoanRepaymentScheduleInstallment(mock(Loan.class), 1, fromDate,
                fromDate.plusDays(28), BigDecimal.valueOf(1000), new BigDecimal(interest), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, false, false, false);

        assertEquals(new BigDecimal(expected), installment.getInterestChargedProratedTill(fromDate.plusDays(14), currency).getAmount());
    }

    private void testBigDecimalSetter(final Consumer<BigDecimal> setter, final Supplier<BigDecimal> getter) {
        // Test non-zero value
        final BigDecimal value = new BigDecimal("123.456789");
        setter.accept(value);
        assertEquals(value.setScale(SCALE, RoundingMode.HALF_EVEN), getter.get());

        // Test zero value
        setter.accept(BigDecimal.ZERO);
        assertNull(getter.get());

        // Test null value
        setter.accept(null);
        assertNull(getter.get());
    }
}
