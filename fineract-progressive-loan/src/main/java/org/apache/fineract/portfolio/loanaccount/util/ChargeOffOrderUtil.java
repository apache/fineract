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

import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;

/**
 * Tells whether a transaction was made before the charge-off of its loan, also when both have the same date.
 */
public final class ChargeOffOrderUtil {

    private ChargeOffOrderUtil() {}

    /**
     * True when the waive or charge adjustment debits deferred income, because the charge-off does not include its
     * amount. A waive dated on the charge-off date always does. A charge adjustment dated on that date does only when
     * it was made before the charge-off.
     */
    public static boolean isAdjustedBeforeChargeOff(final LoanTransaction adjustment, final LoanTransaction chargeOffTransaction) {
        if (!DateUtils.isEqual(adjustment.getTransactionDate(), chargeOffTransaction.getTransactionDate())) {
            return DateUtils.isBefore(adjustment.getTransactionDate(), chargeOffTransaction.getTransactionDate());
        }
        if (!adjustment.isChargeAdjustment()) {
            return true;
        }
        final Long adjustmentId = originalTransaction(adjustment).getId();
        final Long chargeOffId = originalTransaction(chargeOffTransaction).getId();
        return adjustmentId != null && chargeOffId != null && adjustmentId < chargeOffId;
    }

    /**
     * A reverse-replay gives the transaction a new id. The id and the creation time of the first transaction of the
     * REPLAYED chain keep the order in which the transactions were made.
     */
    public static LoanTransaction originalTransaction(final LoanTransaction transaction) {
        LoanTransaction cursor = transaction;
        LoanTransaction replayedFrom = transaction;
        while (replayedFrom != null) {
            cursor = replayedFrom;
            replayedFrom = cursor.getLoanTransactionRelations().stream()
                    .filter(rel -> LoanTransactionRelationTypeEnum.REPLAYED.equals(rel.getRelationType()))
                    .map(LoanTransactionRelation::getToTransaction).findFirst().orElse(null);
        }
        return cursor;
    }
}
