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
import java.math.MathContext;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;

record LoanDeferredChargeEffectiveRatePlan(BigDecimal rate, BigDecimal carryingAmount, BigDecimal unrecognizedAmount, LocalDate asOfDate,
        List<Period> periods) {

    BigDecimal recognizedThrough(final LocalDate exclusiveEnd, final MonetaryCurrency currency, final MathContext mc) {
        if (!DateUtils.isAfter(exclusiveEnd, asOfDate) || periods.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal recognized = BigDecimal.ZERO;
        for (final Period period : periods) {
            if (!DateUtils.isAfter(exclusiveEnd, period.fromDate())) {
                break;
            }
            final long days = DateUtils.getDifferenceInDays(period.fromDate(), period.dueDate());
            if (days <= 0) {
                continue;
            }
            if (!DateUtils.isBefore(exclusiveEnd, period.dueDate())) {
                recognized = recognized.add(period.amortization());
                continue;
            }
            final long elapsed = DateUtils.getDifferenceInDays(period.fromDate(), exclusiveEnd);
            // Round the cumulative amount, as FLAT does. A rounded daily amount can add up to more than the period
            // amount.
            recognized = recognized.add(
                    Money.of(currency, period.amortization().multiply(BigDecimal.valueOf(elapsed)).divide(BigDecimal.valueOf(days), mc))
                            .getAmount());
            break;
        }
        return recognized;
    }

    record Period(LocalDate fromDate, LocalDate dueDate, BigDecimal periodLengthYears, BigDecimal openingCarryingAmount,
            BigDecimal eirIncome, BigDecimal interestEarned, BigDecimal cashFlow, BigDecimal prepaidAmount, BigDecimal amortization,
            BigDecimal closingCarryingAmount, BigDecimal unrecognizedAmount) {
    }
}
