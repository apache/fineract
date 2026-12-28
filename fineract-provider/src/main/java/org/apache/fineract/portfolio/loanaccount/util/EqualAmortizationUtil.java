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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;

/**
 * Shared FLAT / equal-amortization calculator (Capitalized Income, Buy-down Fee, Charge Amortization).
 * <p>
 * Pure function: spreads {@code amount} evenly by day from {@code balanceDate} to {@code windowEndDate}, with optional
 * adjustment segments.
 * <p>
 * <b>Inverted window</b> ({@code balanceDate} after {@code windowEndDate}, e.g. charge due after maturity): the full
 * remaining amount is recognized as soon as {@code tillDate} is on or after the configured {@code windowEndDate}. That
 * matches Capitalized Income–style callers that clamp {@code tillDate} to maturity ({@code = windowEndDate}) on COB and
 * closure; recognition does not require {@code tillDate >= balanceDate}.
 * <p>
 * {@code tillDate} and adjustment dates outside the window are clamped (before {@code balanceDate} → start; after
 * window end → end). Spreading only the remaining amount after a maturity change is done by the caller (rebased
 * {@code amount} / {@code balanceDate}), not by restating history inside this util.
 */
public final class EqualAmortizationUtil {

    private EqualAmortizationUtil() {}

    /**
     * Neutral adjustment segment (waiver, charge adjustment, etc.). Not tied to {@code LoanTransaction}.
     */
    public record AmortizationAdjustment(LocalDate date, BigDecimal amount) {
    }

    public static List<AmortizationAdjustment> toAdjustments(final List<LoanTransaction> adjustmentTransactions) {
        return adjustmentTransactions.stream().map(tx -> new AmortizationAdjustment(tx.getDateOf(), tx.getAmount())).toList();
    }

    public static Money calculateTotalAmortizationTillDate(final BigDecimal amount, final LocalDate balanceDate,
            final List<AmortizationAdjustment> adjustments, final LocalDate windowEndDate, final LocalDate tillDate,
            final MonetaryCurrency currency) {

        // Inverted window: CI clamps tillDate to maturity (= windowEndDate) which is before balanceDate.
        // Recognize in full once tillDate reaches that window end (not only once tillDate >= balanceDate).
        if (balanceDate.isAfter(windowEndDate)) {
            if (tillDate.isBefore(windowEndDate)) {
                return Money.of(currency, BigDecimal.ZERO);
            }
            return recognizePointWindow(amount, adjustments, currency);
        }

        final LocalDate effectiveTillDate = tillDate.isAfter(windowEndDate) ? windowEndDate : tillDate;

        BigDecimal unrecognizedAmount = amount;
        BigDecimal totalAmortizationAmount = BigDecimal.ZERO;
        BigDecimal overAmortizationCorrection = BigDecimal.ZERO;

        final List<AmortizationAdjustment> sortedAdjustments = adjustments.stream()
                .sorted(Comparator.comparing(AmortizationAdjustment::date)).toList();
        LocalDate periodStart = balanceDate;
        for (AmortizationAdjustment adjustment : sortedAdjustments) {
            // Clamp into the amortization window: before balanceDate has no deferred period; after window end is
            // end-loaded.
            LocalDate effectiveAdjustmentDate = adjustment.date();
            if (effectiveAdjustmentDate.isBefore(balanceDate)) {
                effectiveAdjustmentDate = balanceDate;
            } else if (effectiveAdjustmentDate.isAfter(windowEndDate)) {
                effectiveAdjustmentDate = windowEndDate;
            }
            final long daysUntilWindowEnd = DateUtils.getDifferenceInDays(periodStart, windowEndDate);
            final long daysOfPeriod = DateUtils.getDifferenceInDays(periodStart, effectiveAdjustmentDate);
            final BigDecimal periodAmortization = daysUntilWindowEnd == 0L ? BigDecimal.ZERO
                    : unrecognizedAmount.multiply(BigDecimal.valueOf(daysOfPeriod)).divide(BigDecimal.valueOf(daysUntilWindowEnd),
                            MoneyHelper.getMathContext());

            totalAmortizationAmount = totalAmortizationAmount.add(periodAmortization);
            unrecognizedAmount = unrecognizedAmount.subtract(periodAmortization).subtract(adjustment.amount());
            if (MathUtil.isLessThanZero(unrecognizedAmount)) {
                overAmortizationCorrection = overAmortizationCorrection.add(unrecognizedAmount);
                unrecognizedAmount = BigDecimal.ZERO;
            }
            periodStart = effectiveAdjustmentDate;
        }
        if (periodStart.isBefore(effectiveTillDate)) {
            final long daysUntilWindowEnd = DateUtils.getDifferenceInDays(periodStart, windowEndDate);
            final long daysOfPeriod = DateUtils.getDifferenceInDays(periodStart, effectiveTillDate);
            final BigDecimal periodAmortization = daysUntilWindowEnd == 0L ? unrecognizedAmount
                    : unrecognizedAmount.multiply(BigDecimal.valueOf(daysOfPeriod)).divide(BigDecimal.valueOf(daysUntilWindowEnd),
                            MoneyHelper.getMathContext());
            totalAmortizationAmount = totalAmortizationAmount.add(periodAmortization);
        } else if (!effectiveTillDate.isBefore(balanceDate) && (balanceDate.equals(windowEndDate) || periodStart.equals(windowEndDate))) {
            totalAmortizationAmount = totalAmortizationAmount.add(unrecognizedAmount);
        }

        return Money.of(currency, totalAmortizationAmount.add(overAmortizationCorrection));
    }

    /**
     * Zero-length window at recognition: apply adjustments (no day spread) and book the remainder.
     */
    private static Money recognizePointWindow(final BigDecimal amount, final List<AmortizationAdjustment> adjustments,
            final MonetaryCurrency currency) {
        BigDecimal unrecognizedAmount = amount;
        BigDecimal overAmortizationCorrection = BigDecimal.ZERO;
        final List<AmortizationAdjustment> sortedAdjustments = adjustments.stream()
                .sorted(Comparator.comparing(AmortizationAdjustment::date)).toList();
        for (AmortizationAdjustment adjustment : sortedAdjustments) {
            unrecognizedAmount = unrecognizedAmount.subtract(adjustment.amount());
            if (MathUtil.isLessThanZero(unrecognizedAmount)) {
                overAmortizationCorrection = overAmortizationCorrection.add(unrecognizedAmount);
                unrecognizedAmount = BigDecimal.ZERO;
            }
        }
        return Money.of(currency, unrecognizedAmount.add(overAmortizationCorrection));
    }
}
