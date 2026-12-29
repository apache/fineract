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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationPlan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionComparator;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.service.WorkingCapitalLoanTransactionAllocator.LaterChargebacks;

/**
 * Tells one replay which waived amounts the transactions before a waiver can pay.
 *
 * <p>
 * A replay has the waived amounts on the charges from the start. A waiver after a chargeback takes the place of a
 * payment that the chargeback takes back. Before that chargeback, the charge has both amounts, and too little of it is
 * outstanding. This class finds the difference: what the chargebacks after a transaction take back of each charge, as
 * far as a waiver after the chargeback covers it. A waiver does not cover a chargeback that comes after it.
 */
final class WorkingCapitalLoanReplayedChargebacks {

    private static final Comparator<WorkingCapitalLoanTransaction> ORDER = WorkingCapitalLoanTransactionComparator.TRANSACTION_ORDER;

    private final WorkingCapitalLoan loan;
    private final WorkingCapitalLoanChargebackAllocator chargebackAllocator;
    /** The chargebacks and the waivers of the replay, in its order. Empty if the loan does not have both. */
    private final List<WorkingCapitalLoanTransaction> chargebacksAndWaivers;
    /** The split of each repayment that the replay allocated. */
    private final Map<Long, WorkingCapitalLoanAllocationPlan> planByRepaymentId = new HashMap<>();

    WorkingCapitalLoanReplayedChargebacks(final WorkingCapitalLoan loan, final WorkingCapitalLoanChargebackAllocator chargebackAllocator,
            final List<WorkingCapitalLoanTransaction> transactions) {
        this.loan = loan;
        this.chargebackAllocator = chargebackAllocator;
        final boolean hasBoth = transactions.stream().anyMatch(WorkingCapitalLoanReplayedChargebacks::isWaiver)
                && transactions.stream().anyMatch(WorkingCapitalLoanReplayedChargebacks::isChargeback);
        this.chargebacksAndWaivers = hasBoth
                ? transactions.stream().filter(txn -> isWaiver(txn) || isChargeback(txn)).sorted(ORDER).toList()
                : List.of();
    }

    /** What the replay must know before it allocates the repayment. */
    LaterChargebacks after(final WorkingCapitalLoanTransaction repayment) {
        if (chargebacksAndWaivers.isEmpty()) {
            return LaterChargebacks.NONE;
        }
        return new LaterChargebacks() {

            @Override
            public Map<Long, BigDecimal> highestPayableWaived() {
                return coveredByWaivers(repayment,
                        chargeback -> isChargebackOf(chargeback, repayment) ? fullAmountOnEachWaivedCharge(chargeback)
                                : takenBack(chargeback));
            }

            @Override
            public Map<Long, BigDecimal> payableWaived(final WorkingCapitalLoanAllocationPlan plan) {
                return coveredByWaivers(repayment,
                        chargeback -> isChargebackOf(chargeback, repayment) ? takenBack(chargeback, plan) : takenBack(chargeback));
            }
        };
    }

    void repaymentReplayed(final WorkingCapitalLoanTransaction repayment, final WorkingCapitalLoanAllocationPlan plan) {
        planByRepaymentId.put(repayment.getId(), plan);
    }

    /** The waived amount of each charge that covers what the chargebacks after this one take back. */
    Map<Long, BigDecimal> payableWaivedAfter(final WorkingCapitalLoanTransaction chargeback) {
        return coveredByWaivers(chargeback, this::takenBack);
    }

    private Map<Long, BigDecimal> coveredByWaivers(final WorkingCapitalLoanTransaction transaction,
            final Function<WorkingCapitalLoanTransaction, Map<Long, BigDecimal>> takenBack) {
        final Map<Long, BigDecimal> dueAgain = new HashMap<>();
        final Map<Long, BigDecimal> covered = new HashMap<>();
        chargebacksAndWaivers.stream().filter(later -> ORDER.compare(later, transaction) > 0).forEach(later -> {
            if (isChargeback(later)) {
                takenBack.apply(later).forEach((chargeId, amount) -> dueAgain.merge(chargeId, amount, BigDecimal::add));
                return;
            }
            final Long chargeId = waivedCharge(later).getId();
            final BigDecimal amount = later.getTransactionAmount().min(dueAgain.getOrDefault(chargeId, BigDecimal.ZERO));
            if (amount.signum() > 0) {
                dueAgain.merge(chargeId, amount.negate(), BigDecimal::add);
                covered.merge(chargeId, amount, BigDecimal::add);
            }
        });
        return covered;
    }

    /** Empty if the replay did not allocate the repayment yet, because then its payments are not on the charges. */
    private Map<Long, BigDecimal> takenBack(final WorkingCapitalLoanTransaction chargeback) {
        final WorkingCapitalLoanAllocationPlan plan = planByRepaymentId.get(chargedBackTransaction(chargeback).getId());
        return plan == null ? Map.of() : takenBack(chargeback, plan);
    }

    /** What the chargeback takes back of each charge when {@code plan} is the split of its repayment. */
    private Map<Long, BigDecimal> takenBack(final WorkingCapitalLoanTransaction chargeback, final WorkingCapitalLoanAllocationPlan plan) {
        final WorkingCapitalLoanTransaction repayment = chargedBackTransaction(chargeback);
        final BigDecimal alreadyChargedBack = chargebacksAndWaivers.stream()
                .filter(earlier -> isChargebackOf(earlier, repayment) && ORDER.compare(earlier, chargeback) < 0)
                .map(WorkingCapitalLoanTransaction::getTransactionAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return chargebackAllocator.chargesTakenBack(loan, plan, chargeback.getTransactionAmount(), alreadyChargedBack);
    }

    private Map<Long, BigDecimal> fullAmountOnEachWaivedCharge(final WorkingCapitalLoanTransaction chargeback) {
        return chargebacksAndWaivers.stream().filter(WorkingCapitalLoanReplayedChargebacks::isWaiver)
                .map(waiver -> waivedCharge(waiver).getId()).distinct()
                .collect(Collectors.toMap(Function.identity(), chargeId -> chargeback.getTransactionAmount()));
    }

    private static boolean isWaiver(final WorkingCapitalLoanTransaction transaction) {
        return transaction.getTypeOf() == LoanTransactionType.WAIVE_CHARGES;
    }

    private static boolean isChargeback(final WorkingCapitalLoanTransaction transaction) {
        return transaction.getTypeOf() == LoanTransactionType.CHARGEBACK;
    }

    private static boolean isChargebackOf(final WorkingCapitalLoanTransaction transaction, final WorkingCapitalLoanTransaction repayment) {
        return isChargeback(transaction) && repayment.getId().equals(chargedBackTransaction(transaction).getId());
    }

    /** The repayment that the chargeback takes back. */
    static WorkingCapitalLoanTransaction chargedBackTransaction(final WorkingCapitalLoanTransaction chargeback) {
        return chargeback.getLoanTransactionRelations().stream()
                .filter(relation -> relation.getRelationType() == LoanTransactionRelationTypeEnum.CHARGEBACK
                        && relation.getToTransaction() != null)
                .map(WorkingCapitalLoanTransactionRelation::getToTransaction).findFirst()
                .orElseThrow(() -> new IllegalStateException("Chargeback " + chargeback.getId() + " has no original transaction"));
    }

    static WorkingCapitalLoanCharge waivedCharge(final WorkingCapitalLoanTransaction waiver) {
        return waiver.getLoanTransactionRelations().stream().map(WorkingCapitalLoanTransactionRelation::getToCharge)
                .filter(Objects::nonNull).findFirst().orElseThrow(() -> new IllegalStateException(
                        "Charge waiver transaction " + waiver.getId() + " is missing its link to the waived charge"));
    }
}
