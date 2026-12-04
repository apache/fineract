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
import java.util.Objects;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;

/**
 * Amortized loan charges recognize income via deferred-charge amortization, not accrual / accrual activity.
 */
public final class LoanAmortizedChargeAccrualHelper {

    private LoanAmortizedChargeAccrualHelper() {}

    /**
     * Installment fee amount for accrual activity: schedule fee minus amortized fees that belong to the installment
     * (prefer installment-charge link; otherwise due date in the installment period).
     */
    public static BigDecimal feeChargesForAccrualActivity(final Loan loan, final LoanRepaymentScheduleInstallment installment) {
        return MathUtil.subtractToZero(installment.getFeeChargesCharged(), amortizedFeeChargesForInstallment(loan, installment));
    }

    public static Money feeChargesForAccrualActivity(final Loan loan, final LoanRepaymentScheduleInstallment installment,
            final MonetaryCurrency currency) {
        return Money.of(currency, feeChargesForAccrualActivity(loan, installment));
    }

    private static BigDecimal amortizedFeeChargesForInstallment(final Loan loan, final LoanRepaymentScheduleInstallment installment) {
        BigDecimal amortized = BigDecimal.ZERO;
        final int firstInstallmentNumber = fetchFirstNormalInstallmentNumber(loan.getRepaymentScheduleInstallments());
        final boolean isFirstPeriod = Objects.equals(installment.getInstallmentNumber(), firstInstallmentNumber);
        for (final LoanCharge charge : loan.getActiveCharges()) {
            if (!charge.isAmortized() || !charge.isFeeCharge()) {
                continue;
            }
            final LoanInstallmentCharge installmentCharge = charge.getInstallmentLoanCharge(installment.getInstallmentNumber());
            if (installmentCharge != null) {
                amortized = MathUtil.add(amortized, installmentCharge.getAmount());
                continue;
            }
            if (!charge.isDueAtDisbursementOrDownPayment()
                    && charge.isDueInPeriod(installment.getFromDate(), installment.getDueDate(), isFirstPeriod)) {
                amortized = MathUtil.add(amortized, charge.getAmount());
            }
        }
        return MathUtil.nullToZero(amortized);
    }
}
