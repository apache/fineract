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
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanCharge;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanChargePaidBy;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransaction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelation;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanTransactionRelationRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargePaidByRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanChargeRepository;
import org.springframework.stereotype.Component;

/**
 * Finds how much of the charged-back fees and penalties the customer still owes, and when the rest was paid. The
 * delinquency range schedule and the breach schedule add these amounts to the principal, because a chargeback raises
 * the minimum payment by its full amount.
 *
 * <p>
 * Save the transactions, the charges and the charge payments before you call this. Loans without a charged-back fee or
 * penalty do not need the queries, see {@code WorkingCapitalLoanBalance.hasChargedBackCharges}.
 */
@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanChargedBackChargeTracker {

    private final WorkingCapitalLoanChargeRepository chargeRepository;
    private final WorkingCapitalLoanChargePaidByRepository chargePaidByRepository;
    private final WorkingCapitalLoanTransactionRelationRepository relationRepository;

    /** The charged-back fees and penalties that are still outstanding. */
    public BigDecimal outstanding(final Long loanId) {
        return chargeRepository.findChargedBackCharges(loanId).stream().map(WorkingCapitalLoanCharge::getChargedBackOutstanding)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * The payments, waivers and write-offs of the charged-back fees and penalties, with their dates. A payment pays the
     * original amount of a charge first, so the latest reductions of the charge are the ones of its charged-back
     * amount.
     */
    public List<TransactionDateAndAmountHolder> reductions(final WorkingCapitalLoan loan) {
        final List<WorkingCapitalLoanCharge> charges = chargeRepository.findChargedBackCharges(loan.getId()).stream()
                .filter(charge -> reducedAmount(charge).signum() > 0).toList();
        if (charges.isEmpty()) {
            return List.of();
        }
        final List<Long> chargeIds = charges.stream().map(WorkingCapitalLoanCharge::getId).toList();
        final List<WorkingCapitalLoanChargePaidBy> payments = chargePaidByRepository.findActiveByChargeIdInLatestFirst(chargeIds);
        final List<WorkingCapitalLoanTransactionRelation> relations = relationRepository.findActiveLinkedToCharges(chargeIds,
                List.of(LoanTransactionType.CHARGEBACK, LoanTransactionType.WAIVE_CHARGES));
        return charges.stream().map(charge -> reductionsOf(loan, charge, payments, relations)).flatMap(Collection::stream).toList();
    }

    private static List<TransactionDateAndAmountHolder> reductionsOf(final WorkingCapitalLoan loan, final WorkingCapitalLoanCharge charge,
            final List<WorkingCapitalLoanChargePaidBy> payments, final List<WorkingCapitalLoanTransactionRelation> relations) {
        final LocalDate firstChargebackDate = linkedTransactions(charge, relations, LoanTransactionType.CHARGEBACK)
                .map(WorkingCapitalLoanTransaction::getTransactionDate).min(Comparator.naturalOrder()).orElse(null);
        final Stream<TransactionDateAndAmountHolder> paid = payments.stream()
                .filter(payment -> charge.getId().equals(payment.getWcLoanCharge().getId()))
                .map(payment -> new TransactionDateAndAmountHolder(payment.getWcLoanTransaction().getTransactionDate(),
                        payment.getAmount()));
        // The transaction date of a waiver can be before the date on which it was booked. The booking date counts.
        final Stream<TransactionDateAndAmountHolder> waived = linkedTransactions(charge, relations, LoanTransactionType.WAIVE_CHARGES)
                .map(waiver -> new TransactionDateAndAmountHolder(waiver.getSubmittedOnDate(), waiver.getTransactionAmount()));
        final Stream<TransactionDateAndAmountHolder> writtenOff = loan.getWrittenOffOnDate() == null ? Stream.empty()
                : Stream.of(
                        new TransactionDateAndAmountHolder(loan.getWrittenOffOnDate(), MathUtil.nullToZero(charge.getAmountWrittenOff())));
        final List<TransactionDateAndAmountHolder> latestFirst = Stream.of(paid, waived, writtenOff).flatMap(Function.identity())
                .filter(reduction -> firstChargebackDate == null || !DateUtils.isBefore(reduction.transactionDate(), firstChargebackDate))
                .sorted(Comparator.comparing(TransactionDateAndAmountHolder::transactionDate).reversed()).toList();

        final List<TransactionDateAndAmountHolder> result = new ArrayList<>();
        BigDecimal remaining = reducedAmount(charge);
        for (final TransactionDateAndAmountHolder reduction : latestFirst) {
            final BigDecimal amount = remaining.min(reduction.transactionAmount());
            if (amount.signum() > 0) {
                result.add(new TransactionDateAndAmountHolder(reduction.transactionDate(), amount));
                remaining = remaining.subtract(amount);
            }
        }
        return result;
    }

    private static Stream<WorkingCapitalLoanTransaction> linkedTransactions(final WorkingCapitalLoanCharge charge,
            final List<WorkingCapitalLoanTransactionRelation> relations, final LoanTransactionType type) {
        return relations.stream().filter(relation -> charge.getId().equals(relation.getToCharge().getId()))
                .map(WorkingCapitalLoanTransactionRelation::getFromTransaction).filter(transaction -> transaction.getTypeOf() == type);
    }

    private static BigDecimal reducedAmount(final WorkingCapitalLoanCharge charge) {
        return MathUtil.nullToZero(charge.getAmountChargedBack()).subtract(charge.getChargedBackOutstanding());
    }
}
