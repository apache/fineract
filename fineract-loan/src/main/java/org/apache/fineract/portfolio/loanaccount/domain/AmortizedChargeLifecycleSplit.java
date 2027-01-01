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

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationIncomeType;

/**
 * Splits an amortized charge waiver or refund into the still-deferred part and the rest. The rest is a loss for a
 * waiver and a decrease of recognized income for a refund.
 */
public final class AmortizedChargeLifecycleSplit {

    private AmortizedChargeLifecycleSplit() {}

    public record Amounts(BigDecimal recognizedPart, BigDecimal deferredPart) {
    }

    /**
     * {@code deferredAmount} is the charge deferred amount minus losses from earlier active waivers. {@code
     * amountAdjustment} is the balance adjustment already booked. {@code recognized} is net recognized income minus
     * those same earlier losses. The waiver cancels deferred income first, but never more than is still deferred. The
     * rest is a loss: recognized income that payments did not cover, and the part of the fee whose deferred income an
     * earlier charge adjustment already used.
     */
    public static Amounts waive(final BigDecimal deferredAmount, final BigDecimal amountAdjustment, final BigDecimal recognized,
            final BigDecimal waivedAmount) {
        final BigDecimal waived = MathUtil.nullToZero(waivedAmount);
        final BigDecimal stillDeferred = MathUtil.negativeToZero(MathUtil.nullToZero(deferredAmount)
                .subtract(MathUtil.nullToZero(amountAdjustment)).subtract(MathUtil.nullToZero(recognized)));
        final BigDecimal deferred = waived.min(stillDeferred);
        return new Amounts(waived.subtract(deferred), deferred);
    }

    /**
     * A refund reverses recognized income first, then still-deferred income, and never more than the remaining
     * unrecognized amount.
     */
    public static Amounts refund(final BigDecimal recognized, final BigDecimal unrecognized, final BigDecimal refundAmount) {
        final BigDecimal refund = MathUtil.nullToZero(refundAmount);
        final BigDecimal income = MathUtil.nullToZero(recognized).min(refund);
        final BigDecimal deferred = MathUtil.nullToZero(unrecognized).min(MathUtil.negativeToZero(refund.subtract(income)));
        return new Amounts(income, deferred);
    }

    /**
     * The part of {@code refund} that belongs to {@code charge}. Only a fee refund can be shared by more than one
     * charge.
     */
    public static BigDecimal refundedAmount(final LoanTransaction refund, final LoanCharge charge) {
        return MathUtil.nullToZero(refund.getTypeOf().isFeeRefund() ? feeRefundShares(refund).get(charge) : refund.getAmount());
    }

    /**
     * The part of {@code refund} that reversed recognized income of {@code charge}.
     */
    public static BigDecimal reversedIncome(final LoanTransaction refund, final LoanCharge charge) {
        return MathUtil.negativeToZero(refundedAmount(refund, charge).subtract(refund.deferredChargeLifecycleAdjustmentAmount(charge)));
    }

    /**
     * Shares a fee refund between the down-payment fees charged until the refund date, in proportion to the fee
     * amounts. The last fee gets the remainder. The result is empty when the loan has no such fee.
     */
    public static Map<LoanCharge, BigDecimal> feeRefundShares(final LoanTransaction feeRefund) {
        final List<LoanCharge> downPaymentFees = DownPaymentFees.chargedBy(feeRefund.getLoan(), feeRefund.getTransactionDate());
        final BigDecimal feeBase = downPaymentFees.stream().map(LoanCharge::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        final Map<LoanCharge, BigDecimal> shares = new LinkedHashMap<>();
        if (!MathUtil.isGreaterThanZero(feeBase) || !MathUtil.isGreaterThanZero(feeRefund.getAmount())) {
            return shares;
        }
        BigDecimal allocated = BigDecimal.ZERO;
        for (int index = 0; index < downPaymentFees.size(); index++) {
            final LoanCharge fee = downPaymentFees.get(index);
            final BigDecimal share = index == downPaymentFees.size() - 1 ? feeRefund.getAmount().subtract(allocated)
                    : Money.of(feeRefund.getLoan().getCurrency(),
                            feeRefund.getAmount().multiply(fee.amount()).divide(feeBase, MoneyHelper.getMathContext())).getAmount();
            allocated = allocated.add(share);
            shares.put(fee, share);
        }
        return shares;
    }

    /**
     * The part of a refund that decreases income which the amortization credited to interest income. It is zero for a
     * transaction without a stored split and for charges with the fee income type.
     */
    public static BigDecimal recognizedInterestIncome(final LoanTransaction refund) {
        if (refund.getUnrecognizedIncomePortion() == null) {
            return BigDecimal.ZERO;
        }
        if (refund.getTypeOf().isChargeRefund()) {
            // The refunded charge has a negative amount. The other charges are the ones that the refund pays.
            return refund.getLoanChargesPaid().stream().filter(chargePaidBy -> MathUtil.isLessThanZero(chargePaidBy.getAmount()))
                    .map(LoanChargePaidBy::getLoanCharge).anyMatch(AmortizedChargeLifecycleSplit::isAmortizedToInterestIncome)
                            ? MathUtil.negativeToZero(refund.getAmount().subtract(refund.getUnrecognizedIncomePortion()))
                            : BigDecimal.ZERO;
        }
        if (refund.getTypeOf().isFeeRefund()) {
            return feeRefundShares(refund).keySet().stream().filter(AmortizedChargeLifecycleSplit::isAmortizedToInterestIncome)
                    .map(fee -> reversedIncome(refund, fee)).reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        return BigDecimal.ZERO;
    }

    private static boolean isAmortizedToInterestIncome(final LoanCharge charge) {
        return charge.isAmortized() && charge.getAmortizationIncomeType() == ChargeAmortizationIncomeType.INTEREST;
    }
}
