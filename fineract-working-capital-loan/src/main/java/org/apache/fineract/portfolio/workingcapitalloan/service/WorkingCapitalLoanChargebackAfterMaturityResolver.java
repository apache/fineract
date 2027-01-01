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
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.ChargebackAfterMaturity;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.springframework.stereotype.Component;

/**
 * Finds the chargebacks of a loan that are dated after its maturity date. The delinquency range schedule and the breach
 * schedule use the same result, so they always agree on the dates.
 *
 * <p>
 * The source is the transactions and not the amortization schedule, because the schedule keeps only the latest discount
 * fee. The transactions show what the customer owed on each date.
 */
@Component
@RequiredArgsConstructor
public class WorkingCapitalLoanChargebackAfterMaturityResolver {

    private static final List<LoanTransactionType> DISBURSED_TYPES = List.of(LoanTransactionType.DISBURSEMENT,
            LoanTransactionType.DISCOUNT_FEE);

    private final WorkingCapitalLoanTransactionRepository transactionRepository;
    private final WorkingCapitalLoanChargedBackChargeTracker chargedBackChargeTracker;

    /**
     * The chargebacks after the maturity date, in date order. Save the transactions and their allocations before you
     * call this.
     *
     * <p>
     * When two chargebacks follow one payoff, only the first one is after the maturity date. The second one comes when
     * an amount is already owed again. On one day the payments come first, then the refunds, then the chargebacks. A
     * chargeback that an overpayment pays in full makes no principal owed, so it is not in the result.
     */
    public List<ChargebackAfterMaturity> resolve(final WorkingCapitalLoan loan) {
        final Long loanId = loan.getId();
        // Most loans have no chargeback, so they need only this query.
        final List<TransactionDateAndAmountHolder> chargebacksDueAgain = transactionRepository.fetchChargebackDateAndAmountDueAgain(loanId)
                .stream().filter(chargeback -> MathUtil.isGreaterThanZero(chargeback.transactionAmount())).toList();
        if (chargebacksDueAgain.isEmpty()) {
            return List.of();
        }
        final BalanceChanges changes = balanceChanges(loan);

        final List<ChargebackAfterMaturity> result = new ArrayList<>();
        // Less than zero while the loan is overpaid.
        BigDecimal owed = BigDecimal.ZERO;
        LocalDate paidOffOn = null;
        for (final LocalDate date : changes.dates()) {
            owed = owed.add(amountOn(changes.disbursed(), date)).subtract(amountOn(changes.paid(), date));
            if (owed.signum() <= 0 && paidOffOn == null) {
                paidOffOn = date;
            }
            owed = owed.add(amountOn(changes.refunded(), date));
            if (owed.signum() > 0) {
                paidOffOn = null;
            }
            if (paidOffOn != null && DateUtils.isBefore(paidOffOn, date)
                    && MathUtil.isGreaterThanZero(amountOn(chargebacksDueAgain, date))) {
                result.add(new ChargebackAfterMaturity(date, paidOffOn));
            }
            owed = owed.add(amountOn(changes.chargedBack(), date));
            if (owed.signum() > 0) {
                paidOffOn = null;
            }
        }
        return List.copyOf(result);
    }

    /**
     * The amount that the customer owes at the end of each date with a transaction: the principal and the charged-back
     * fees and penalties. It is zero while the loan is paid off or overpaid. Save the transactions and their
     * allocations before you call this.
     */
    public NavigableMap<LocalDate, BigDecimal> amountOwedByDate(final WorkingCapitalLoan loan) {
        final BalanceChanges changes = balanceChanges(loan);
        final NavigableMap<LocalDate, BigDecimal> result = new TreeMap<>();
        BigDecimal owed = BigDecimal.ZERO;
        for (final LocalDate date : changes.dates()) {
            owed = owed.add(amountOn(changes.disbursed(), date)).subtract(amountOn(changes.paid(), date))
                    .add(amountOn(changes.refunded(), date)).add(amountOn(changes.chargedBack(), date));
            result.put(date, owed.max(BigDecimal.ZERO));
        }
        return result;
    }

    private BalanceChanges balanceChanges(final WorkingCapitalLoan loan) {
        final Long loanId = loan.getId();
        final List<TransactionDateAndAmountHolder> disbursed = transactionRepository.fetchTransactionDateAndAmount(loanId, DISBURSED_TYPES);
        // The paid amounts do not include the payments of charges, because the charges are not part of the balance.
        // The balance includes the charged-back fees and penalties, so their payments are added.
        final List<TransactionDateAndAmountHolder> paidCharges = loan.getBalance() != null && loan.getBalance().hasChargedBackCharges()
                ? chargedBackChargeTracker.reductions(loan)
                : List.of();
        final List<TransactionDateAndAmountHolder> paid = Stream.of(
                transactionRepository.fetchTransactionDateAndAmountWithoutCharges(loanId,
                        LoanTransactionType.getRepaymentLikeTransactionTypes()),
                transactionRepository.fetchTransactionDateAndAmount(loanId, List.of(LoanTransactionType.DISCOUNT_FEE_ADJUSTMENT)),
                paidCharges).flatMap(List::stream).toList();
        final List<TransactionDateAndAmountHolder> refunded = transactionRepository.fetchTransactionDateAndAmount(loanId,
                List.of(LoanTransactionType.CREDIT_BALANCE_REFUND));
        final List<TransactionDateAndAmountHolder> chargedBack = transactionRepository.findActiveChargebackAmounts(loanId);
        final List<LocalDate> dates = Stream.of(disbursed, paid, refunded, chargedBack).flatMap(List::stream)
                .map(TransactionDateAndAmountHolder::transactionDate).distinct().sorted().toList();
        return new BalanceChanges(disbursed, paid, refunded, chargedBack, dates);
    }

    private static BigDecimal amountOn(final List<TransactionDateAndAmountHolder> amounts, final LocalDate date) {
        return TransactionDateAndAmountHolder.sumBetween(amounts, date, date);
    }

    /** The transactions that change the amount owed, and their dates in order. */
    private record BalanceChanges(List<TransactionDateAndAmountHolder> disbursed, List<TransactionDateAndAmountHolder> paid,
            List<TransactionDateAndAmountHolder> refunded, List<TransactionDateAndAmountHolder> chargedBack, List<LocalDate> dates) {
    }
}
