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

import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;

/**
 * Foreclosure Accrual helpers for charge amortization: strip amortized fees from the foreclosure fee Accrual and from
 * fee receivable. Inclusion of a fee in foreclosure detail itself stays in {@code LoanForeclosureDetailService} /
 * early-termination detail — this class only measures the amortized part of that detail and builds Accrual PaidBy for
 * the non-amortized remainder.
 * <p>
 * Which installment-fee slices count as “in detail” must stay aligned with progressive / cumulative foreclosure and
 * early-termination detail ({@code LoanForeclosureDetailService}, {@code fetchEarlyTerminationDetail}): progressive
 * keeps the current installment’s slice and past-due ones; cumulative keeps slices whose due date is on or before
 * foreclosure; charges due after the foreclosure date are out. Keep those rules in sync when either side changes.
 */
public final class LoanForeclosureNonAmortizedFeeHelper {

    private LoanForeclosureNonAmortizedFeeHelper() {}

    /**
     * Outstanding amortized fees that are already included in foreclosure / early-termination fee detail (so Accrual
     * can subtract them: {@code detail.fee − this − receivable}).
     */
    public static Money amortizedFeesIncludedInForeclosureDetail(final Loan loan, final LocalDate foreClosureDate,
            final MonetaryCurrency currency) {
        Money total = Money.zero(currency);
        final LoanRepaymentScheduleInstallment currentInstallment = loan.getRelatedRepaymentScheduleInstallment(foreClosureDate);
        final boolean progressive = loan.isProgressiveSchedule();
        for (final LoanCharge charge : loan.getActiveCharges()) {
            if (!charge.isAmortized() || !charge.isFeeCharge()) {
                continue;
            }
            total = total.plus(chargeOutstandingInForeclosureDetail(charge, currentInstallment, foreClosureDate, currency, progressive));
        }
        return total;
    }

    /**
     * Fee portion of an Accrual / repayment / charge-payment / accrual-adjustment that belongs to non-amortized
     * charges. Amortized fee payments must not shrink foreclosure fee receivable (Accrual never booked them).
     */
    public static Money nonAmortizedFeePortion(final LoanTransaction transaction, final MonetaryCurrency currency) {
        Money amortizedFeePaid = Money.zero(currency);
        for (final LoanChargePaidBy paidBy : transaction.getLoanChargesPaid()) {
            final LoanCharge charge = paidBy.getLoanCharge();
            if (charge != null && charge.isFeeCharge() && charge.isAmortized()) {
                amortizedFeePaid = amortizedFeePaid.plus(Money.of(currency, paidBy.getAmount()));
            }
        }
        Money nonAmortized = transaction.getFeeChargesPortion(currency).minus(amortizedFeePaid);
        if (nonAmortized.isLessThanZero()) {
            return Money.zero(currency);
        }
        return nonAmortized;
    }

    /**
     * Accrual PaidBy for one charge at foreclosure: non-amortized fee or penalty still in foreclosure detail, minus
     * what was already accrued for that charge. Returns zero for amortized fees.
     */
    public static Money foreclosureAccrualPaidByAmount(final Loan loan, final LoanCharge charge, final LocalDate foreClosureDate,
            final MonetaryCurrency currency) {
        if (!charge.isActive() || charge.isAmortized() || (!charge.isFeeCharge() && !charge.isPenaltyCharge())) {
            return Money.zero(currency);
        }
        final LoanRepaymentScheduleInstallment currentInstallment = loan.getRelatedRepaymentScheduleInstallment(foreClosureDate);
        final Money inDetail = chargeOutstandingInForeclosureDetail(charge, currentInstallment, foreClosureDate, currency,
                loan.isProgressiveSchedule());
        if (!inDetail.isGreaterThanZero()) {
            return Money.zero(currency);
        }
        Money receivable = alreadyAccruedForCharge(loan, charge, foreClosureDate, currency).minus(charge.getAmountPaid(currency));
        if (receivable.isLessThanZero()) {
            receivable = Money.zero(currency);
        }
        Money paidBy = inDetail.minus(receivable);
        if (paidBy.isLessThanZero()) {
            return Money.zero(currency);
        }
        return paidBy;
    }

    private static Money alreadyAccruedForCharge(final Loan loan, final LoanCharge charge, final LocalDate tillDate,
            final MonetaryCurrency currency) {
        Money accrued = Money.zero(currency);
        for (final LoanTransaction transaction : loan.getLoanTransactions()) {
            if (transaction.isReversed() || DateUtils.isAfter(transaction.getTransactionDate(), tillDate)) {
                continue;
            }
            final LoanTransactionType type = transaction.getTypeOf();
            if (!type.isAccrual() && !type.isAccrualAdjustment()) {
                continue;
            }
            for (final LoanChargePaidBy paidBy : transaction.getLoanChargesPaid()) {
                if (paidBy.getLoanCharge() == null || !paidBy.getLoanCharge().equals(charge)) {
                    continue;
                }
                final Money amount = Money.of(currency, paidBy.getAmount());
                accrued = type.isAccrual() ? accrued.plus(amount) : accrued.minus(amount);
            }
        }
        if (accrued.isLessThanZero()) {
            return Money.zero(currency);
        }
        return accrued;
    }

    private static Money chargeOutstandingInForeclosureDetail(final LoanCharge charge,
            final LoanRepaymentScheduleInstallment currentInstallment, final LocalDate foreClosureDate, final MonetaryCurrency currency,
            final boolean progressive) {
        if (!charge.isActive() || isAwaitingDisbursement(charge) || isDueAfterForeclosure(charge, foreClosureDate)) {
            return Money.zero(currency);
        }
        if (charge.isInstalmentFee() && !charge.installmentCharges().isEmpty()) {
            Money total = Money.zero(currency);
            for (final LoanInstallmentCharge installmentCharge : charge.installmentCharges()) {
                final LoanRepaymentScheduleInstallment installment = installmentCharge.getRepaymentInstallment();
                if (!isInstallmentFeeSliceInDetail(installment, currentInstallment, foreClosureDate, progressive)) {
                    continue;
                }
                total = total.plus(installmentCharge.getAmountOutstanding(currency));
            }
            return total;
        }
        return charge.getAmountOutstanding(currency);
    }

    /**
     * Progressive foreclosure detail keeps the current installment-fee slice and past-due ones. Cumulative detail only
     * keeps slices whose due date is on or before foreclosure.
     */
    private static boolean isInstallmentFeeSliceInDetail(final LoanRepaymentScheduleInstallment installment,
            final LoanRepaymentScheduleInstallment currentInstallment, final LocalDate foreClosureDate, final boolean progressive) {
        if (!progressive) {
            return !DateUtils.isBefore(foreClosureDate, installment.getDueDate());
        }
        return installment.equals(currentInstallment) || !DateUtils.isBefore(foreClosureDate, installment.getDueDate());
    }

    private static boolean isDueAfterForeclosure(final LoanCharge charge, final LocalDate foreClosureDate) {
        return charge.getDueLocalDate() != null && DateUtils.isAfter(charge.getDueLocalDate(), foreClosureDate);
    }

    private static boolean isAwaitingDisbursement(final LoanCharge charge) {
        if (charge.isDownPaymentFeeAwaitingDisbursement()) {
            return true;
        }
        if (charge.isTrancheDisbursementCharge() && charge.getTrancheDisbursementCharge() != null) {
            final LoanDisbursementDetails details = charge.getTrancheDisbursementCharge().getloanDisbursementDetails();
            return details != null && details.actualDisbursementDate() == null;
        }
        return false;
    }
}
