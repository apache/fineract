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
package org.apache.fineract.portfolio.loanaccount.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil.AmortizationAdjustment;

/**
 * FLAT recognizable amounts for deferred-charge COB and the read schedule. After a window-end change the remaining
 * amount is spread from the first not-yet-recognized day; {@link EqualAmortizationUtil} itself is unchanged.
 */
final class LoanDeferredChargeFlatRecognition {

    private LoanDeferredChargeFlatRecognition() {}

    record WindowState(boolean remainingSplit, LocalDate windowStart, BigDecimal recognizedBefore, LocalDate previousWindowEnd,
            LocalDate currentWindowEnd) {

        static WindowState original(final LocalDate currentWindowEnd) {
            return new WindowState(false, null, BigDecimal.ZERO, null, currentWindowEnd);
        }
    }

    static BigDecimal recognizedFromMappings(final List<AmortizationAllocationMappingDTO> mappings) {
        BigDecimal recognized = BigDecimal.ZERO;
        for (final AmortizationAllocationMappingDTO mapping : mappings) {
            final BigDecimal amount = MathUtil.nullToZero(mapping.getAmount());
            if (mapping.getAmortizationType() == AmortizationType.AM_ADJ) {
                recognized = recognized.subtract(amount);
            } else {
                recognized = recognized.add(amount);
            }
        }
        return recognized;
    }

    static BigDecimal remainingToRecognize(final LoanDeferredChargeBalance balance, final BigDecimal alreadyRecognized) {
        return MathUtil.subtract(balance.getAmount(), MathUtil.nullToZero(balance.getAmountAdjustment()), alreadyRecognized);
    }

    static LocalDate firstUnrecognizedDay(final LoanDeferredChargeBalance balance, final List<AmortizationAllocationMappingDTO> mappings) {
        LocalDate lastRecognized = null;
        for (final AmortizationAllocationMappingDTO mapping : mappings) {
            if (mapping.getAmortizationDate() == null) {
                continue;
            }
            if (lastRecognized == null || mapping.getAmortizationDate().isAfter(lastRecognized)) {
                lastRecognized = mapping.getAmortizationDate();
            }
        }
        return lastRecognized == null ? balance.getDate() : lastRecognized.plusDays(1);
    }

    /**
     * Persist the window last used by COB. A later window-end change stores the remaining-window start and income
     * already recognized before that day.
     */
    static void persistWindowState(final LoanDeferredChargeBalance balance, final LocalDate currentWindowEnd,
            final List<AmortizationAllocationMappingDTO> mappings, final BigDecimal alreadyRecognized) {
        final LocalDate applied = balance.getAppliedWindowEndDate();
        if (applied == null) {
            balance.setAppliedWindowEndDate(currentWindowEnd);
            return;
        }
        if (applied.equals(currentWindowEnd)) {
            return;
        }
        balance.setWindowStartDate(firstUnrecognizedDay(balance, mappings));
        balance.setRecognizedBeforeWindow(MathUtil.nullToZero(alreadyRecognized));
        balance.setAppliedWindowEndDate(currentWindowEnd);
    }

    static WindowState bookingWindow(final LoanDeferredChargeBalance balance, final LocalDate currentWindowEnd,
            final List<AmortizationAllocationMappingDTO> mappings, final BigDecimal alreadyRecognized) {
        final LocalDate applied = balance.getAppliedWindowEndDate();
        if (balance.getWindowStartDate() != null && applied != null && applied.equals(currentWindowEnd)) {
            return new WindowState(true, balance.getWindowStartDate(), MathUtil.nullToZero(balance.getRecognizedBeforeWindow()), null,
                    currentWindowEnd);
        }
        if (applied != null && !applied.equals(currentWindowEnd)) {
            return pendingWindow(balance, currentWindowEnd, mappings, alreadyRecognized, applied);
        }
        return WindowState.original(currentWindowEnd);
    }

    static WindowState planWindow(final LoanDeferredChargeBalance balance, final LocalDate currentWindowEnd,
            final List<AmortizationAllocationMappingDTO> mappings, final BigDecimal alreadyRecognized) {
        // After full recognition keep the stored remaining-window split so the plan still matches booked history.
        if (!MathUtil.isGreaterThanZero(remainingToRecognize(balance, alreadyRecognized))) {
            if (balance.getWindowStartDate() != null) {
                final LocalDate planEnd = balance.getAppliedWindowEndDate() != null ? balance.getAppliedWindowEndDate() : currentWindowEnd;
                return new WindowState(true, balance.getWindowStartDate(), MathUtil.nullToZero(balance.getRecognizedBeforeWindow()), null,
                        planEnd);
            }
            // Termination and accelerate charge-off shorten maturity without a remaining-window rebase. Remap the
            // contractual plan onto the current installments instead of treating that shorten as a pending rebase.
            return WindowState.original(currentWindowEnd);
        }
        return bookingWindow(balance, currentWindowEnd, mappings, alreadyRecognized);
    }

    static BigDecimal bookedRecognizable(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final WindowState window, final LocalDate exclusiveEnd, final MonetaryCurrency currency) {
        if (!window.remainingSplit()) {
            return originalRecognizable(balance, adjustments, window.currentWindowEnd(), exclusiveEnd, currency);
        }
        return capAtNetDeferred(balance, adjustments, remainingRecognizable(balance, adjustments, window, exclusiveEnd, currency));
    }

    static BigDecimal planRecognizable(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final WindowState window, final LocalDate exclusiveEnd, final MonetaryCurrency currency) {
        if (!window.remainingSplit()) {
            return originalRecognizable(balance, adjustments, window.currentWindowEnd(), exclusiveEnd, currency);
        }
        final LocalDate windowStart = Objects.requireNonNull(window.windowStart());
        if (!exclusiveEnd.isAfter(windowStart)) {
            return capAtNetDeferred(balance, adjustments, elapsedPlan(balance, adjustments, window, exclusiveEnd, currency));
        }
        return capAtNetDeferred(balance, adjustments, elapsedPlan(balance, adjustments, window, windowStart, currency)
                .add(remainingUtil(balance, adjustments, window, exclusiveEnd, currency)));
    }

    /**
     * Cap uses the adjustments supplied by the caller. COB catch-up passes only adjustments dated on or before
     * {@code tillDate}, so a later charge adjustment does not zero the remaining-window target of an earlier day.
     */
    private static BigDecimal capAtNetDeferred(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final BigDecimal recognizable) {
        BigDecimal adjustmentTotal = BigDecimal.ZERO;
        if (adjustments != null) {
            for (final AmortizationAdjustment adjustment : adjustments) {
                adjustmentTotal = adjustmentTotal.add(MathUtil.nullToZero(adjustment.amount()));
            }
        }
        final BigDecimal netDeferred = MathUtil.subtract(balance.getAmount(), adjustmentTotal);
        if (recognizable.compareTo(netDeferred) > 0) {
            return MathUtil.negativeToZero(netDeferred);
        }
        return recognizable;
    }

    static BigDecimal originalRecognizable(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final LocalDate windowEnd, final LocalDate exclusiveEnd, final MonetaryCurrency currency) {
        final LocalDate balanceDate = Objects.requireNonNull(balance.getDate());
        final BigDecimal amount = Objects.requireNonNull(balance.getAmount());
        final LocalDate resolvedWindowEnd = Objects.requireNonNull(windowEnd);
        final LocalDate resolvedExclusiveEnd = Objects.requireNonNull(exclusiveEnd);
        if (balanceDate.isBefore(resolvedWindowEnd) && !resolvedExclusiveEnd.isAfter(balanceDate)) {
            return BigDecimal.ZERO;
        }
        final boolean invertedWindow = balanceDate.isAfter(resolvedWindowEnd);
        final boolean windowReached = !resolvedExclusiveEnd.isBefore(resolvedWindowEnd);
        final List<AmortizationAdjustment> adjustmentsTillExclusiveEnd = invertedWindow || windowReached ? adjustments
                : adjustments.stream().filter(adjustment -> adjustment.date() == null || adjustment.date().isBefore(resolvedExclusiveEnd))
                        .toList();
        return EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, balanceDate, adjustmentsTillExclusiveEnd, resolvedWindowEnd,
                resolvedExclusiveEnd, currency).getAmount();
    }

    private static WindowState pendingWindow(final LoanDeferredChargeBalance balance, final LocalDate currentWindowEnd,
            final List<AmortizationAllocationMappingDTO> mappings, final BigDecimal alreadyRecognized, final LocalDate previousWindowEnd) {
        return new WindowState(true, firstUnrecognizedDay(balance, mappings), MathUtil.nullToZero(alreadyRecognized), previousWindowEnd,
                currentWindowEnd);
    }

    private static BigDecimal remainingRecognizable(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final WindowState window, final LocalDate exclusiveEnd, final MonetaryCurrency currency) {
        return MathUtil.nullToZero(window.recognizedBefore()).add(remainingUtil(balance, adjustments, window, exclusiveEnd, currency));
    }

    private static BigDecimal remainingUtil(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final WindowState window, final LocalDate exclusiveEnd, final MonetaryCurrency currency) {
        final LocalDate windowStart = Objects.requireNonNull(window.windowStart());
        final LocalDate windowEnd = Objects.requireNonNull(window.currentWindowEnd());
        final boolean remainingWindowStarted = exclusiveEnd.isAfter(windowStart)
                || (windowStart.equals(windowEnd) && !exclusiveEnd.isBefore(windowEnd)) || windowStart.isAfter(windowEnd);
        if (!remainingWindowStarted) {
            return BigDecimal.ZERO;
        }
        final List<AmortizationAdjustment> laterAdjustments = laterAdjustments(adjustments, windowStart);
        final BigDecimal remainingAmount = remainingUtilAmount(balance, adjustments, windowStart, window.recognizedBefore());
        if (!MathUtil.isGreaterThanZero(remainingAmount) && laterAdjustments.isEmpty()) {
            return BigDecimal.ZERO;
        }
        final boolean invertedWindow = windowStart.isAfter(windowEnd);
        final boolean windowReached = !exclusiveEnd.isBefore(windowEnd);
        final LocalDate resolvedExclusiveEnd = exclusiveEnd.isBefore(windowStart) && !invertedWindow ? windowStart : exclusiveEnd;
        final List<AmortizationAdjustment> adjustmentsTillExclusiveEnd = invertedWindow || windowReached ? laterAdjustments
                : laterAdjustments.stream()
                        .filter(adjustment -> adjustment.date() == null || adjustment.date().isBefore(resolvedExclusiveEnd)).toList();
        return EqualAmortizationUtil.calculateTotalAmortizationTillDate(MathUtil.negativeToZero(remainingAmount), windowStart,
                adjustmentsTillExclusiveEnd, windowEnd, resolvedExclusiveEnd, currency).getAmount();
    }

    private static BigDecimal elapsedPlan(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final WindowState window, final LocalDate exclusiveEnd, final MonetaryCurrency currency) {
        if (window.previousWindowEnd() != null) {
            final List<AmortizationAdjustment> earlier = earlierAdjustments(adjustments, window.windowStart());
            return originalRecognizable(balance, earlier, window.previousWindowEnd(), exclusiveEnd, currency);
        }
        return interpolatedElapsed(balance, window, exclusiveEnd, currency);
    }

    private static BigDecimal interpolatedElapsed(final LoanDeferredChargeBalance balance, final WindowState window,
            final LocalDate exclusiveEnd, final MonetaryCurrency currency) {
        final LocalDate balanceDate = Objects.requireNonNull(balance.getDate());
        final LocalDate windowStart = Objects.requireNonNull(window.windowStart());
        if (!exclusiveEnd.isAfter(balanceDate) || !windowStart.isAfter(balanceDate)) {
            return exclusiveEnd.isAfter(windowStart) || exclusiveEnd.equals(windowStart) ? MathUtil.nullToZero(window.recognizedBefore())
                    : BigDecimal.ZERO;
        }
        final LocalDate elapsedEnd = exclusiveEnd.isBefore(windowStart) ? exclusiveEnd : windowStart;
        final long daysTotal = DateUtils.getDifferenceInDays(balanceDate, windowStart);
        final long daysTill = DateUtils.getDifferenceInDays(balanceDate, elapsedEnd);
        if (daysTotal <= 0L) {
            return MathUtil.nullToZero(window.recognizedBefore());
        }
        final BigDecimal interpolated = MathUtil.nullToZero(window.recognizedBefore()).multiply(BigDecimal.valueOf(daysTill))
                .divide(BigDecimal.valueOf(daysTotal), MoneyHelper.getMathContext());
        return Money.of(currency, interpolated).getAmount();
    }

    private static BigDecimal remainingUtilAmount(final LoanDeferredChargeBalance balance, final List<AmortizationAdjustment> adjustments,
            final LocalDate windowStart, final BigDecimal recognizedBefore) {
        BigDecimal earlierAdjustments = BigDecimal.ZERO;
        for (final AmortizationAdjustment adjustment : adjustments) {
            if (adjustment.date() != null && adjustment.date().isBefore(windowStart)) {
                earlierAdjustments = earlierAdjustments.add(MathUtil.nullToZero(adjustment.amount()));
            }
        }
        return MathUtil.subtract(balance.getAmount(), earlierAdjustments, recognizedBefore);
    }

    private static List<AmortizationAdjustment> laterAdjustments(final List<AmortizationAdjustment> adjustments,
            final LocalDate windowStart) {
        return adjustments.stream().filter(adjustment -> adjustment.date() == null || !adjustment.date().isBefore(windowStart)).toList();
    }

    private static List<AmortizationAdjustment> earlierAdjustments(final List<AmortizationAdjustment> adjustments,
            final LocalDate windowStart) {
        return adjustments.stream().filter(adjustment -> adjustment.date() != null && adjustment.date().isBefore(windowStart)).toList();
    }
}
