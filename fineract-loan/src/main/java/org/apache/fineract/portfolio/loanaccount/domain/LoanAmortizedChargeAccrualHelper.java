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

import static org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper.fetchFirstNormalInstallmentNumber;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;

/**
 * Amortized loan charges recognize income via deferred-charge amortization, not accrual / accrual activity.
 */
public final class LoanAmortizedChargeAccrualHelper {

    private LoanAmortizedChargeAccrualHelper() {}

    /**
     * Installment fee amount for accrual / accrual activity: schedule fee minus amortized fees that belong to the
     * installment (prefer installment-charge link; otherwise the unallocated paid remainder on the truncated period
     * before re-aged slices, or the due-date installment when there are no slices).
     */
    public static BigDecimal feeChargesForAccrualActivity(final Loan loan, final LoanRepaymentScheduleInstallment installment) {
        final BigDecimal scheduleFee = MathUtil.nullToZero(installment.getFeeChargesCharged());
        // Loans without amortized fees keep the schedule fee unchanged
        if (!hasAmortizedFee(loan)) {
            return scheduleFee;
        }
        if (!hasNonAmortizedFeeOnInstallment(loan, installment)) {
            // Schedule vs per-charge equal-amortization pennies must not create Activity when every fee is amortized.
            return BigDecimal.ZERO;
        }
        return MathUtil.subtractToZero(scheduleFee, amortizedFeeChargesForInstallment(loan, installment));
    }

    public static Money feeChargesForAccrualActivity(final Loan loan, final LoanRepaymentScheduleInstallment installment,
            final MonetaryCurrency currency) {
        return Money.of(currency, feeChargesForAccrualActivity(loan, installment));
    }

    /**
     * Installment fee paid that accrual may recognise: the fee paid on the installment minus what was paid on its
     * amortized fees, which recognize their income through the deferred charge amortization.
     */
    public static BigDecimal feeChargesPaidForAccrualActivity(final Loan loan, final LoanRepaymentScheduleInstallment installment) {
        final BigDecimal feePaid = MathUtil.nullToZero(installment.getFeeChargesPaid());
        if (!hasAmortizedFee(loan)) {
            return feePaid;
        }
        return MathUtil.subtractToZero(feePaid, amortizedFeeChargesPaidForInstallment(loan, installment));
    }

    private static boolean hasAmortizedFee(final Loan loan) {
        for (final LoanCharge charge : loan.getActiveCharges()) {
            if (charge.isFeeCharge() && charge.isAmortized()) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasNonAmortizedFeeOnInstallment(final Loan loan, final LoanRepaymentScheduleInstallment installment) {
        final int firstInstallmentNumber = fetchFirstNormalInstallmentNumber(loan.getRepaymentScheduleInstallments());
        final boolean isFirstPeriod = Objects.equals(installment.getInstallmentNumber(), firstInstallmentNumber);
        for (final LoanCharge charge : loan.getActiveCharges()) {
            if (!charge.isFeeCharge() || charge.isAmortized()) {
                continue;
            }
            if (!installmentChargesOn(charge, installment).isEmpty()) {
                return true;
            }
            if (!charge.isDueAtDisbursementOrDownPayment()
                    && charge.isDueInPeriod(installment.getFromDate(), installment.getDueDate(), isFirstPeriod)) {
                return true;
            }
        }
        return false;
    }

    private static BigDecimal amortizedFeeChargesForInstallment(final Loan loan, final LoanRepaymentScheduleInstallment installment) {
        BigDecimal amortized = BigDecimal.ZERO;
        final int firstInstallmentNumber = fetchFirstNormalInstallmentNumber(loan.getRepaymentScheduleInstallments());
        final boolean isFirstPeriod = Objects.equals(installment.getInstallmentNumber(), firstInstallmentNumber);
        for (final LoanCharge charge : loan.getActiveCharges()) {
            if (!charge.isAmortized() || !charge.isFeeCharge()) {
                continue;
            }
            final List<LoanInstallmentCharge> installmentCharges = installmentChargesOn(charge, installment);
            if (!installmentCharges.isEmpty()) {
                for (final LoanInstallmentCharge installmentCharge : installmentCharges) {
                    amortized = MathUtil.add(amortized, installmentCharge.getAmount());
                }
                continue;
            }
            // After re-age, only the outstanding part is spread into installment charges; any already-paid part stays
            // on the truncated schedule period that ends when the re-aged slices start (not necessarily the original
            // due-date period). Subtract only that remainder, and only on the installment that holds it.
            if (!charge.isDueAtDisbursementOrDownPayment() && holdsUnallocatedAmortizedRemainder(charge, installment, isFirstPeriod)) {
                BigDecimal allocatedToInstallments = BigDecimal.ZERO;
                for (final LoanInstallmentCharge allocated : charge.installmentCharges()) {
                    allocatedToInstallments = MathUtil.add(allocatedToInstallments, allocated.getAmount());
                }
                amortized = MathUtil.add(amortized, MathUtil.subtractToZero(charge.getAmount(), allocatedToInstallments));
            }
        }
        return MathUtil.nullToZero(amortized);
    }

    private static BigDecimal amortizedFeeChargesPaidForInstallment(final Loan loan, final LoanRepaymentScheduleInstallment installment) {
        BigDecimal paid = BigDecimal.ZERO;
        final int firstInstallmentNumber = fetchFirstNormalInstallmentNumber(loan.getRepaymentScheduleInstallments());
        final boolean isFirstPeriod = Objects.equals(installment.getInstallmentNumber(), firstInstallmentNumber);
        for (final LoanCharge charge : loan.getActiveCharges()) {
            if (!charge.isAmortized() || !charge.isFeeCharge()) {
                continue;
            }
            final List<LoanInstallmentCharge> installmentCharges = installmentChargesOn(charge, installment);
            if (!installmentCharges.isEmpty()) {
                for (final LoanInstallmentCharge installmentCharge : installmentCharges) {
                    paid = MathUtil.add(paid, installmentCharge.getAmountPaid());
                }
                continue;
            }
            if (!charge.isDueAtDisbursementOrDownPayment() && holdsUnallocatedAmortizedRemainder(charge, installment, isFirstPeriod)) {
                BigDecimal paidOnInstallments = BigDecimal.ZERO;
                for (final LoanInstallmentCharge allocated : charge.installmentCharges()) {
                    paidOnInstallments = MathUtil.add(paidOnInstallments, allocated.getAmountPaid());
                }
                paid = MathUtil.add(paid, MathUtil.subtractToZero(charge.getAmountPaid(), paidOnInstallments));
            }
        }
        return MathUtil.nullToZero(paid);
    }

    /**
     * The installment charges of the loan charge on the installment. An acceleration carries the re-aged slices of the
     * removed installments onto the accelerated one, so it can hold several installment charges of the same loan
     * charge.
     */
    private static List<LoanInstallmentCharge> installmentChargesOn(final LoanCharge charge,
            final LoanRepaymentScheduleInstallment installment) {
        return charge.installmentCharges().stream().filter(installmentCharge -> Objects.equals(installment.getInstallmentNumber(),
                installmentCharge.getRepaymentInstallment().getInstallmentNumber())).toList();
    }

    private static boolean holdsUnallocatedAmortizedRemainder(final LoanCharge charge, final LoanRepaymentScheduleInstallment installment,
            final boolean isFirstPeriod) {
        if (charge.installmentCharges().isEmpty()) {
            return charge.isDueInPeriod(installment.getFromDate(), installment.getDueDate(), isFirstPeriod);
        }
        LocalDate earliestSliceFrom = null;
        for (final LoanInstallmentCharge allocated : charge.installmentCharges()) {
            final LocalDate fromDate = allocated.getRepaymentInstallment().getFromDate();
            if (earliestSliceFrom == null || DateUtils.isBefore(fromDate, earliestSliceFrom)) {
                earliestSliceFrom = fromDate;
            }
        }
        // Paid remainder sits on the truncated period whose due date is the start of the earliest re-aged slice.
        return earliestSliceFrom != null && DateUtils.isEqual(installment.getDueDate(), earliestSliceFrom);
    }
}
