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
package org.apache.fineract.portfolio.loanaccount.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.util.Set;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.junit.jupiter.api.Test;

class ChargeOffOrderUtilTest {

    private static final LocalDate CHARGE_OFF_DATE = LocalDate.of(2026, 3, 10);

    @Test
    void differentDatesAreOrderedByDate() {
        final LoanTransaction chargeOff = transaction(5L, CHARGE_OFF_DATE, false);

        assertTrue(ChargeOffOrderUtil.isAdjustedBeforeChargeOff(transaction(9L, CHARGE_OFF_DATE.minusDays(1), true), chargeOff));
        assertFalse(ChargeOffOrderUtil.isAdjustedBeforeChargeOff(transaction(1L, CHARGE_OFF_DATE.plusDays(1), true), chargeOff));
    }

    @Test
    void waiveOnTheChargeOffDateIsAlwaysBefore() {
        final LoanTransaction chargeOff = transaction(5L, CHARGE_OFF_DATE, false);

        assertTrue(ChargeOffOrderUtil.isAdjustedBeforeChargeOff(transaction(9L, CHARGE_OFF_DATE, false), chargeOff));
    }

    @Test
    void chargeAdjustmentOnTheChargeOffDateIsOrderedById() {
        final LoanTransaction chargeOff = transaction(5L, CHARGE_OFF_DATE, false);

        assertTrue(ChargeOffOrderUtil.isAdjustedBeforeChargeOff(transaction(4L, CHARGE_OFF_DATE, true), chargeOff));
        assertFalse(ChargeOffOrderUtil.isAdjustedBeforeChargeOff(transaction(6L, CHARGE_OFF_DATE, true), chargeOff));
        assertFalse(ChargeOffOrderUtil.isAdjustedBeforeChargeOff(transaction(null, CHARGE_OFF_DATE, true), chargeOff));
    }

    @Test
    void replayedTransactionsKeepTheOrderOfTheirOriginals() {
        final LoanTransaction chargeOff = transaction(5L, CHARGE_OFF_DATE, false);
        final LoanTransaction original = transaction(4L, CHARGE_OFF_DATE, true);
        final LoanTransaction firstReplay = replayOf(original, 7L);
        final LoanTransaction secondReplay = replayOf(firstReplay, 8L);

        assertSame(original, ChargeOffOrderUtil.originalTransaction(secondReplay));
        assertTrue(ChargeOffOrderUtil.isAdjustedBeforeChargeOff(secondReplay, chargeOff));
    }

    private static LoanTransaction replayOf(final LoanTransaction replayed, final Long id) {
        final LoanTransaction replay = transaction(id, CHARGE_OFF_DATE, true);
        final LoanTransactionRelation relation = mock(LoanTransactionRelation.class);
        lenient().when(relation.getRelationType()).thenReturn(LoanTransactionRelationTypeEnum.REPLAYED);
        lenient().when(relation.getToTransaction()).thenReturn(replayed);
        lenient().when(replay.getLoanTransactionRelations()).thenReturn(Set.of(relation));
        return replay;
    }

    private static LoanTransaction transaction(final Long id, final LocalDate date, final boolean chargeAdjustment) {
        final LoanTransaction transaction = mock(LoanTransaction.class);
        lenient().when(transaction.getId()).thenReturn(id);
        lenient().when(transaction.getTransactionDate()).thenReturn(date);
        lenient().when(transaction.isChargeAdjustment()).thenReturn(chargeAdjustment);
        lenient().when(transaction.getLoanTransactionRelations()).thenReturn(Set.of());
        return transaction;
    }
}
