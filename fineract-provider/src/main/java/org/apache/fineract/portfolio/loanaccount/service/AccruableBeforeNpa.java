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

import static org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper.fetchFirstNormalInstallmentNumber;
import static org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper.isInPeriod;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanScheduleGeneratorFactory;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;

/**
 * What a loan could accrue before it stopped accruing as NPA: everything due by {@code accruedTill} (which does not
 * move while the loan is NPA), plus the in-progress installment's interest up to it (nothing if the loan turned NPA
 * before its first accrual), net of waivers. Everything, once the loan is closed or overpaid.
 */
final class AccruableBeforeNpa {

    private final Loan loan;
    private final LoanScheduleGeneratorFactory loanScheduleFactory;
    private final LocalDate accruedTill;
    private final boolean settled;
    private final int firstInstallmentNumber;
    private LoanScheduleGenerator scheduleGenerator;

    AccruableBeforeNpa(final Loan loan, final LoanBalanceService loanBalanceService,
            final LoanScheduleGeneratorFactory loanScheduleFactory) {
        this.loan = loan;
        this.loanScheduleFactory = loanScheduleFactory;
        this.accruedTill = loan.getAccruedTill();
        this.settled = loan.isClosed() || loanBalanceService.isOverPaid(loan);
        this.firstInstallmentNumber = fetchFirstNormalInstallmentNumber(loan.getRepaymentScheduleInstallments());
    }

    boolean isAccruable(final LocalDate dueDate) {
        return settled || (accruedTill != null && dueDate != null && !DateUtils.isBefore(accruedTill, dueDate));
    }

    boolean isChargeAccruable(final LoanCharge loanCharge, final LoanRepaymentScheduleInstallment installment) {
        return isAccruable(loanCharge.isInstalmentFee() ? installment.getDueDate() : loanCharge.getDueLocalDate());
    }

    BigDecimal interest(final LoanRepaymentScheduleInstallment installment) {
        final BigDecimal net = MathUtil.subtractToZero(MathUtil.nullToZero(installment.getInterestCharged()),
                MathUtil.nullToZero(installment.getInterestWaived()));
        if (isAccruable(installment.getDueDate())) {
            return net;
        }
        if (accruedTill == null || !loan.isInterestBearing()
                || !isInPeriod(accruedTill, installment, installment.getInstallmentNumber().equals(firstInstallmentNumber))) {
            return BigDecimal.ZERO;
        }
        if (scheduleGenerator == null) {
            final LoanProductRelatedDetail productDetail = loan.getLoanProductRelatedDetail();
            scheduleGenerator = loanScheduleFactory.create(productDetail.getLoanScheduleType(), productDetail.getInterestMethod());
        }
        return MathUtil.min(net, MathUtil.toBigDecimal(scheduleGenerator.getPeriodInterestTillDate(installment, accruedTill)), false);
    }
}
