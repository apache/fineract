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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Set;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationIncomeType;
import org.junit.jupiter.api.Test;

class AmortizedChargeLifecycleSplitTest {

    @Test
    void unpaidWaiveExpensesRecognizedIncomeAndCancelsTheStillDeferredPart() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.waive(bd("10.00"), BigDecimal.ZERO, bd("3.00"),
                bd("10.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("3.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("7.00");
    }

    @Test
    void partlyPaidWaiveCancelsDeferredIncomeWhenThePaymentCoversRecognizedIncome() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.waive(bd("10.00"), BigDecimal.ZERO, bd("3.00"),
                bd("6.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("0.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("6.00");
    }

    @Test
    void partlyPaidWaiveExpensesRecognizedIncomeThatThePaymentDidNotCover() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.waive(bd("10.00"), BigDecimal.ZERO, bd("7.00"),
                bd("6.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("3.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("3.00");
    }

    @Test
    void fullyRecognizedWaiveIsEntirelyALoss() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.waive(bd("10.00"), BigDecimal.ZERO, bd("10.00"),
                bd("10.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("10.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("0.00");
    }

    @Test
    void nothingRecognizedWaiveCancelsTheWholeDeferredAmount() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.waive(bd("10.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, bd("10.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("0.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("10.00");
    }

    @Test
    void waiveAfterChargeAdjustmentCancelsOnlyTheIncomeStillDeferredAndExpensesTheRest() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.waive(bd("10.00"), bd("7.00"), bd("1.44"),
                bd("10.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("8.44");
        assertThat(split.deferredPart()).isEqualByComparingTo("1.56");
    }

    @Test
    void refundReversesRecognizedIncomeFirstThenStillDeferredIncome() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.refund(bd("3.00"), bd("7.00"), bd("4.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("3.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("1.00");
    }

    @Test
    void refundDoesNotCancelMoreDeferredIncomeThanRemainsUnrecognized() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.refund(bd("1.00"), bd("2.00"), bd("10.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("1.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("2.00");
    }

    @Test
    void refundSmallerThanRecognizedIncomeReversesIncomeOnly() {
        final AmortizedChargeLifecycleSplit.Amounts split = AmortizedChargeLifecycleSplit.refund(bd("3.00"), bd("7.00"), bd("2.00"));

        assertThat(split.recognizedPart()).isEqualByComparingTo("2.00");
        assertThat(split.deferredPart()).isEqualByComparingTo("0.00");
    }

    @Test
    void chargeRefundReversesInterestIncomeOnlyForTheRefundedCharge() {
        final LoanCharge interestCharge = mock(LoanCharge.class);
        when(interestCharge.isAmortized()).thenReturn(true);
        when(interestCharge.getAmortizationIncomeType()).thenReturn(ChargeAmortizationIncomeType.INTEREST);
        final LoanCharge feeCharge = mock(LoanCharge.class);
        when(feeCharge.isAmortized()).thenReturn(true);
        when(feeCharge.getAmortizationIncomeType()).thenReturn(ChargeAmortizationIncomeType.FEE);
        final LoanTransaction refund = mock(LoanTransaction.class);
        when(refund.getTypeOf()).thenReturn(LoanTransactionType.CHARGE_REFUND);
        when(refund.getAmount()).thenReturn(bd("4.00"));
        when(refund.getUnrecognizedIncomePortion()).thenReturn(bd("1.00"));

        when(refund.getLoanChargesPaid()).thenReturn(Set.of(new LoanChargePaidBy(refund, interestCharge, bd("-4.00"), null),
                new LoanChargePaidBy(refund, feeCharge, bd("4.00"), 1)));
        assertThat(AmortizedChargeLifecycleSplit.recognizedInterestIncome(refund)).isEqualByComparingTo("3.00");

        when(refund.getLoanChargesPaid()).thenReturn(Set.of(new LoanChargePaidBy(refund, feeCharge, bd("-4.00"), null),
                new LoanChargePaidBy(refund, interestCharge, bd("4.00"), 1)));
        assertThat(AmortizedChargeLifecycleSplit.recognizedInterestIncome(refund)).isEqualByComparingTo("0.00");
    }

    @Test
    void refundWithoutAStoredSplitHasNoInterestIncomePart() {
        final LoanTransaction refund = mock(LoanTransaction.class);

        assertThat(AmortizedChargeLifecycleSplit.recognizedInterestIncome(refund)).isEqualByComparingTo("0.00");
    }

    private static BigDecimal bd(final String value) {
        return new BigDecimal(value);
    }
}
