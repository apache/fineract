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
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LoanTransactionTest {

    private static final LocalDate DATE = LocalDate.of(2026, 10, 22);

    private final LoanTransaction saved = transaction(DATE, 10L);

    @Test
    void transactionOnLaterDateIsMadeAfter() {
        assertThat(transaction(DATE.plusDays(1), 5L).isMadeAfter(saved)).isTrue();
    }

    @Test
    void transactionOnEarlierDateIsNotMadeAfter() {
        assertThat(transaction(DATE.minusDays(1), 15L).isMadeAfter(saved)).isFalse();
    }

    @Test
    void transactionOnSameDateIsMadeAfterWhenSavedAfter() {
        assertThat(transaction(DATE, 11L).isMadeAfter(saved)).isTrue();
        assertThat(transaction(DATE, 9L).isMadeAfter(saved)).isFalse();
    }

    @Test
    void unsavedTransactionOnSameDateIsMadeAfter() {
        assertThat(transaction(DATE, null).isMadeAfter(saved)).isTrue();
    }

    @Test
    void chargeAdjustmentOfDownPaymentFeeOfUndoneTrancheIsReversedWithIt() {
        final LoanDisbursementDetails tranche = mock(LoanDisbursementDetails.class);
        final LoanCharge downPaymentFee = mock(LoanCharge.class);
        doReturn(true).when(downPaymentFee).isDownPaymentFeeOf(tranche);

        assertThat(chargeAdjustmentOf(downPaymentFee).isWaiverPaymentOrAdjustmentOfChargeOfTranche(tranche)).isTrue();
    }

    @Test
    void chargeAdjustmentOfTrancheDisbursementChargeOfUndoneTrancheIsReversedWithIt() {
        final LoanDisbursementDetails tranche = mock(LoanDisbursementDetails.class);
        final LoanCharge trancheFee = mock(LoanCharge.class);
        doReturn(true).when(trancheFee).isTrancheDisbursementChargeOf(tranche);

        assertThat(chargeAdjustmentOf(trancheFee).isWaiverPaymentOrAdjustmentOfChargeOfTranche(tranche)).isTrue();
    }

    @Test
    void chargeAdjustmentOfChargeThatStaysOnTheLoanIsNotReversed() {
        // Specified-due-date charge, or a tranche charge of another tranche: undo last keeps it, so keeps its
        // adjustment.
        final LoanDisbursementDetails tranche = mock(LoanDisbursementDetails.class);
        final LoanCharge otherCharge = mock(LoanCharge.class);

        assertThat(chargeAdjustmentOf(otherCharge).isWaiverPaymentOrAdjustmentOfChargeOfTranche(tranche)).isFalse();
    }

    @Test
    void reversedChargeAdjustmentIsNotReversedAgain() {
        final LoanDisbursementDetails tranche = mock(LoanDisbursementDetails.class);
        final LoanCharge downPaymentFee = mock(LoanCharge.class);
        doReturn(true).when(downPaymentFee).isDownPaymentFeeOf(tranche);
        final LoanTransaction adjustment = chargeAdjustmentOf(downPaymentFee);
        doReturn(false).when(adjustment).isChargeAdjustment();

        assertThat(adjustment.isWaiverPaymentOrAdjustmentOfChargeOfTranche(tranche)).isFalse();
    }

    private static LoanTransaction chargeAdjustmentOf(final LoanCharge charge) {
        final LoanTransactionRelation relation = mock(LoanTransactionRelation.class);
        doReturn(LoanTransactionRelationTypeEnum.CHARGE_ADJUSTMENT).when(relation).getRelationType();
        doReturn(charge).when(relation).getToCharge();
        final LoanTransaction transaction = mock(LoanTransaction.class, CALLS_REAL_METHODS);
        doReturn(true).when(transaction).isChargeAdjustment();
        doReturn(false).when(transaction).isChargesWaiver();
        doReturn(false).when(transaction).isChargePayment();
        doReturn(Set.of(relation)).when(transaction).getLoanTransactionRelations();
        return transaction;
    }

    private static LoanTransaction transaction(final LocalDate date, final Long id) {
        final LoanTransaction transaction = mock(LoanTransaction.class, CALLS_REAL_METHODS);
        doReturn(date).when(transaction).getTransactionDate();
        doReturn(id).when(transaction).getId();
        return transaction;
    }
}
