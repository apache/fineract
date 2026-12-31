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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRelationTypeEnum;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanproduct.domain.AllocationType;
import org.apache.fineract.portfolio.loanproduct.domain.CreditAllocationStrategy;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationPlan;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationPlan.ChargeAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.data.WorkingCapitalLoanAllocationRequest.ChargeBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargePaidBy;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCreditAllocationRule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionAllocation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.springframework.stereotype.Component;

/**
 * Splits a chargeback and books the split on the balance, the charges and the allocation of the chargeback. The
 * chargeback command and the replay of the transactions use the same split.
 *
 * <p>
 * The credit allocation strategy of the loan controls the split. With {@code PRINCIPAL_ONLY} the full amount is
 * principal. With {@code RULE_BASED} the amount is taken from the portions that the original repayment paid, in the
 * order of the rule. A chargeback takes only what the earlier chargebacks of the same repayment did not take.
 *
 * <p>
 * The overpayment of the loan pays the chargeback back at once, as far as it reaches. The stored portions are what is
 * left: the amounts that are due again.
 */
@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanChargebackAllocator {

    private final WorkingCapitalLoanAllocationRequestFactory allocationRequestFactory;
    private final WorkingCapitalLoanPaymentAllocationProcessor allocationProcessor;

    public record Result(WorkingCapitalLoanTransactionAllocation allocation, boolean hadStoredAllocation, boolean allocationChanged) {
    }

    /**
     * Splits the chargeback and books the split. The caller saves the balance, the charges, the chargeback and the
     * allocation.
     *
     * @param charges
     *            the active charges of the loan, in the order in which payments pay them
     * @param original
     *            the repayment that is charged back, with its current allocation
     * @param originalChargesPaidBy
     *            the charge payments of the repayment, in any order
     * @param alreadyChargedBack
     *            the total amount of the earlier chargebacks of the repayment
     */
    public Result allocate(final WorkingCapitalLoan loan, final WorkingCapitalLoanBalance balance,
            final List<WorkingCapitalLoanCharge> charges, final WorkingCapitalLoanTransaction chargeback,
            final WorkingCapitalLoanTransaction original, final List<WorkingCapitalLoanChargePaidBy> originalChargesPaidBy,
            final BigDecimal alreadyChargedBack) {
        return allocate(loan, balance, charges, chargeback, original, originalChargesPaidBy, alreadyChargedBack, Map.of());
    }

    /**
     * As the method above, for a replay.
     *
     * @param payableWaived
     *            the waived amount of each charge that takes the place of what the chargebacks after this one take back
     */
    public Result allocate(final WorkingCapitalLoan loan, final WorkingCapitalLoanBalance balance,
            final List<WorkingCapitalLoanCharge> charges, final WorkingCapitalLoanTransaction chargeback,
            final WorkingCapitalLoanTransaction original, final List<WorkingCapitalLoanChargePaidBy> originalChargesPaidBy,
            final BigDecimal alreadyChargedBack, final Map<Long, BigDecimal> payableWaived) {
        final Map<Long, WorkingCapitalLoanCharge> chargesById = charges.stream()
                .collect(Collectors.toMap(WorkingCapitalLoanCharge::getId, Function.identity()));
        final BigDecimal originalPrincipal = original == null || original.getAllocation() == null ? BigDecimal.ZERO
                : MathUtil.nullToZero(original.getAllocation().getPrincipalPortion());
        final ChargedBackAmounts amounts = splitByStrategy(loan, chargeback.getTransactionAmount(), originalPrincipal,
                inPaymentOrder(charges, originalChargesPaidBy), MathUtil.nullToZero(alreadyChargedBack));
        final WorkingCapitalLoanAllocationPlan split = payBackFromOverpayment(loan, charges, chargeback.getTransactionDate(), amounts,
                MathUtil.nullToZero(balance.getOverpaymentAmount()).max(BigDecimal.ZERO), payableWaived);

        balance.applyChargeback(split);
        split.chargeAllocations().forEach(allocation -> chargesById.get(allocation.chargeId()).chargeBack(allocation.amount()));
        linkToCharges(chargeback, split.chargeAllocations(), chargesById);
        return storeAllocation(chargeback, split);
    }

    /**
     * What a chargeback takes back of each charge when {@code plan} is the split of the repayment. The result does not
     * include what the overpayment pays back.
     */
    Map<Long, BigDecimal> chargesTakenBack(final WorkingCapitalLoan loan, final WorkingCapitalLoanAllocationPlan plan,
            final BigDecimal amount, final BigDecimal alreadyChargedBack) {
        return splitByStrategy(loan, amount, plan.principalPortion(), plan.chargeAllocations(), alreadyChargedBack).charges().stream()
                .collect(Collectors.toMap(ChargeAllocation::chargeId, ChargeAllocation::amount, BigDecimal::add));
    }

    /**
     * The charge payments in the order in which payments pay the charges. The ids of the stored rows do not give this
     * order, because one flush can insert the rows in a different order.
     */
    private static List<ChargeAllocation> inPaymentOrder(final List<WorkingCapitalLoanCharge> charges,
            final List<WorkingCapitalLoanChargePaidBy> chargesPaidBy) {
        return charges.stream()
                .flatMap(charge -> chargesPaidBy.stream().filter(paidBy -> charge.getId().equals(paidBy.getWcLoanCharge().getId()))
                        .map(paidBy -> new ChargeAllocation(charge.getId(), charge.isPenaltyCharge(), paidBy.getAmount())))
                .toList();
    }

    private static ChargedBackAmounts splitByStrategy(final WorkingCapitalLoan loan, final BigDecimal amount,
            final BigDecimal originalPrincipal, final List<ChargeAllocation> originalCharges, final BigDecimal alreadyChargedBack) {
        final List<WorkingCapitalLoanCreditAllocationRule> rules = loan.getCreditAllocationRules();
        final CreditAllocationStrategy strategy = WorkingCapitalLoanCreditAllocationRule.resolveAllocationStrategy(rules,
                LoanTransactionType.CHARGEBACK);
        if (strategy != CreditAllocationStrategy.RULE_BASED) {
            return new ChargedBackAmounts(amount, List.of(), BigDecimal.ZERO);
        }
        final List<AllocationType> order = rules.stream()
                .filter(rule -> rule.getTransactionType().getLoanTransactionType() == LoanTransactionType.CHARGEBACK).findFirst()
                .orElseThrow().getAllocationTypes();
        final List<OriginalPortion> portions = originalPortions(order, originalPrincipal, originalCharges);

        // The chargebacks of one repayment take its portions one after the other. Thus, the part of this chargeback is
        // what all of them take together, less what the earlier ones took.
        final BigDecimal chargedBackInTotal = alreadyChargedBack.add(amount);
        BigDecimal portionStart = BigDecimal.ZERO;
        BigDecimal principal = BigDecimal.ZERO;
        BigDecimal remainder = amount;
        final List<ChargeAllocation> chargeAmounts = new ArrayList<>();
        for (final OriginalPortion portion : portions) {
            final BigDecimal portionEnd = portionStart.add(portion.amount());
            final BigDecimal taken = chargedBackInTotal.min(portionEnd).subtract(alreadyChargedBack.max(portionStart)).max(BigDecimal.ZERO);
            portionStart = portionEnd;
            if (taken.signum() == 0) {
                continue;
            }
            remainder = remainder.subtract(taken);
            if (portion.charge() == null) {
                principal = principal.add(taken);
            } else {
                chargeAmounts.add(new ChargeAllocation(portion.charge().chargeId(), portion.charge().penalty(), taken));
            }
        }
        return new ChargedBackAmounts(principal, chargeAmounts, remainder);
    }

    /**
     * What the original repayment paid, in the order of the rule. A fee or penalty portion has one entry per charge.
     */
    private static List<OriginalPortion> originalPortions(final List<AllocationType> order, final BigDecimal originalPrincipal,
            final List<ChargeAllocation> originalCharges) {
        final List<OriginalPortion> portions = new ArrayList<>();
        for (final AllocationType type : order) {
            switch (type) {
                case PRINCIPAL -> portions.add(new OriginalPortion(null, originalPrincipal));
                case FEE, PENALTY -> originalCharges.stream().filter(charge -> charge.penalty() == (type == AllocationType.PENALTY))
                        .forEach(charge -> portions.add(new OriginalPortion(charge, charge.amount())));
                default -> {
                    // A working capital loan has no interest.
                }
            }
        }
        return portions;
    }

    /**
     * Lets the overpayment pay back as much as it can. The remainder is the part of the original repayment that was an
     * overpayment itself, so the overpayment pays this part first. The default payment allocation rule gives the order
     * for the other portions. A remainder that the overpayment does not pay is principal, because the money left the
     * overpayment to pay other principal or a refund.
     *
     * <p>
     * In a replay, a later waiver can already cover the charge. The overpayment does not pay the part that is waived.
     */
    private WorkingCapitalLoanAllocationPlan payBackFromOverpayment(final WorkingCapitalLoan loan,
            final List<WorkingCapitalLoanCharge> charges, final LocalDate transactionDate, final ChargedBackAmounts amounts,
            final BigDecimal overpayment, final Map<Long, BigDecimal> payableWaived) {
        final BigDecimal remainderPaidBack = amounts.remainder().min(overpayment);
        final BigDecimal principal = amounts.principal().add(amounts.remainder()).subtract(remainderPaidBack);
        final BigDecimal available = overpayment.subtract(remainderPaidBack);
        if (amounts.charges().isEmpty()) {
            final BigDecimal principalPaidBack = principal.min(available);
            return new WorkingCapitalLoanAllocationPlan(principal.subtract(principalPaidBack), BigDecimal.ZERO, BigDecimal.ZERO,
                    remainderPaidBack.add(principalPaidBack), List.of());
        }

        final Map<Long, BigDecimal> chargeAmounts = amounts.charges().stream()
                .collect(Collectors.toMap(ChargeAllocation::chargeId, ChargeAllocation::amount));
        final List<ChargeBalance> chargeBalances = charges
                .stream().filter(charge -> chargeAmounts.containsKey(charge.getId())).map(charge -> new ChargeBalance(charge.getId(),
                        notWaived(charge, chargeAmounts.get(charge.getId()), payableWaived), charge.getDueDate(), charge.isPenaltyCharge()))
                .toList();
        final WorkingCapitalLoanAllocationPlan paidBack = allocationProcessor
                .plan(allocationRequestFactory.buildByDefaultRule(loan, transactionDate, available, principal, chargeBalances));

        final Map<Long, BigDecimal> chargesPaidBack = paidBack.chargeAllocations().stream()
                .collect(Collectors.toMap(ChargeAllocation::chargeId, ChargeAllocation::amount, BigDecimal::add));
        final List<ChargeAllocation> dueAgain = amounts.charges().stream()
                .map(charge -> new ChargeAllocation(charge.chargeId(), charge.penalty(),
                        charge.amount().subtract(chargesPaidBack.getOrDefault(charge.chargeId(), BigDecimal.ZERO))))
                .filter(charge -> charge.amount().signum() > 0).toList();
        return new WorkingCapitalLoanAllocationPlan(principal.subtract(paidBack.principalPortion()), sum(dueAgain, false),
                sum(dueAgain, true), overpayment.subtract(paidBack.overpaymentPortion()), dueAgain);
    }

    private static BigDecimal notWaived(final WorkingCapitalLoanCharge charge, final BigDecimal takenBack,
            final Map<Long, BigDecimal> payableWaived) {
        return charge.getAmountOutstanding().add(payableWaived.getOrDefault(charge.getId(), BigDecimal.ZERO)).min(BigDecimal.ZERO)
                .add(takenBack).max(BigDecimal.ZERO);
    }

    private static BigDecimal sum(final List<ChargeAllocation> charges, final boolean penalty) {
        return charges.stream().filter(charge -> charge.penalty() == penalty).map(ChargeAllocation::amount).reduce(BigDecimal.ZERO,
                BigDecimal::add);
    }

    /**
     * Links the chargeback to each charge that it made due again, and removes the links that a replay made obsolete.
     */
    private static void linkToCharges(final WorkingCapitalLoanTransaction chargeback, final List<ChargeAllocation> chargesDueAgain,
            final Map<Long, WorkingCapitalLoanCharge> chargesById) {
        final List<Long> chargeIds = chargesDueAgain.stream().map(ChargeAllocation::chargeId).toList();
        chargeback.getLoanTransactionRelations()
                .removeIf(relation -> isChargeLink(relation) && !chargeIds.contains(relation.getToCharge().getId()));
        final List<Long> linkedChargeIds = chargeback.getLoanTransactionRelations().stream()
                .filter(WorkingCapitalLoanChargebackAllocator::isChargeLink).map(relation -> relation.getToCharge().getId()).toList();
        chargeIds.stream().filter(chargeId -> !linkedChargeIds.contains(chargeId))
                .forEach(chargeId -> chargeback.getLoanTransactionRelations().add(WorkingCapitalLoanTransactionRelation
                        .linkToCharge(chargeback, chargesById.get(chargeId), LoanTransactionRelationTypeEnum.CHARGEBACK)));
    }

    private static boolean isChargeLink(final WorkingCapitalLoanTransactionRelation relation) {
        return relation.getRelationType() == LoanTransactionRelationTypeEnum.CHARGEBACK && relation.getToCharge() != null;
    }

    private static Result storeAllocation(final WorkingCapitalLoanTransaction chargeback, final WorkingCapitalLoanAllocationPlan split) {
        final WorkingCapitalLoanTransactionAllocation stored = chargeback.getAllocation();
        if (stored == null) {
            return new Result(WorkingCapitalLoanTransactionAllocation.forPortions(chargeback, split.principalPortion(),
                    split.feeChargesPortion(), split.penaltyChargesPortion(), split.overpaymentPortion()), false, true);
        }
        final boolean changed = differs(stored.getPrincipalPortion(), split.principalPortion())
                || differs(stored.getFeeChargesPortion(), split.feeChargesPortion())
                || differs(stored.getPenaltyChargesPortion(), split.penaltyChargesPortion())
                || differs(stored.getOverpaymentPortion(), split.overpaymentPortion());
        stored.setPrincipalPortion(split.principalPortion());
        stored.setFeeChargesPortion(split.feeChargesPortion());
        stored.setPenaltyChargesPortion(split.penaltyChargesPortion());
        stored.setOverpaymentPortion(split.overpaymentPortion());
        return new Result(stored, true, changed);
    }

    private static boolean differs(final BigDecimal stored, final BigDecimal recalculated) {
        return MathUtil.nullToZero(stored).compareTo(recalculated) != 0;
    }

    /** A part of the original repayment. The charge is null for the principal. */
    private record OriginalPortion(ChargeAllocation charge, BigDecimal amount) {
    }

    /**
     * What a chargeback takes back before the overpayment pays any of it. The remainder is the part above all that the
     * original repayment paid on principal and charges.
     */
    private record ChargedBackAmounts(BigDecimal principal, List<ChargeAllocation> charges, BigDecimal remainder) {
    }
}
