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
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;

public final class LoanBalanceCalculator {

    private LoanBalanceCalculator() {}

    public static BigDecimal calculateChargesDueAtDisbursement(final Collection<LoanCharge> activeCharges) {
        return activeCharges.stream() //
                .filter(LoanCharge::isDueAtDisbursement) //
                .map(LoanCharge::amount) //
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static BigDecimal calculateTotalInterestCharged(final LoanSummary summary,
            final List<LoanRepaymentScheduleInstallment> installments, final MonetaryCurrency currency) {
        return summary.calculateTotalInterestCharged(installments, currency).getAmount();
    }

    public static Money calculateTotalPaidInRepayments(final List<LoanTransaction> loanTransactions, final MonetaryCurrency currency) {
        Money cumulativePaid = Money.zero(currency);

        for (final LoanTransaction repayment : loanTransactions) {
            if (repayment.isRepaymentLikeType() && !repayment.isReversed()) {
                cumulativePaid = cumulativePaid.plus(repayment.getAmount(currency));
            }
        }

        return cumulativePaid;
    }

    public static Money calculateTotalPrincipalOutstandingUntil(final List<LoanRepaymentScheduleInstallment> installments,
            final MonetaryCurrency currency, final LocalDate date) {
        return installments.stream()
                .filter(installment -> installment.getDueDate().isBefore(date) || installment.getDueDate().isEqual(date))
                .map(installment -> installment.getPrincipalOutstanding(currency)).reduce(Money.zero(currency), Money::add);
    }

    public static Money calculateTotalInterestOutstanding(final List<LoanRepaymentScheduleInstallment> installments,
            final MonetaryCurrency currency) {
        Money cumulativeInterest = Money.zero(currency);

        for (final LoanRepaymentScheduleInstallment scheduledRepayment : installments) {
            cumulativeInterest = cumulativeInterest.plus(scheduledRepayment.getInterestOutstanding(currency));
        }

        return cumulativeInterest;
    }
}
