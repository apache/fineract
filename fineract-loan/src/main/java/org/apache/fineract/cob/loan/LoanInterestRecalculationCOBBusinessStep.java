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
package org.apache.fineract.cob.loan;

import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRate;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRatePeriod;
import org.apache.fineract.portfolio.floatingrates.domain.FloatingRateRepository;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.LoanInterestRecalculationCalculator;
import org.apache.fineract.portfolio.loanaccount.rescheduleloan.domain.LoanRescheduleRequestRepository;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformService;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductFloatingRates;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LoanInterestRecalculationCOBBusinessStep implements LoanCOBBusinessStep {

    private final LoanWritePlatformService loanWritePlatformService;
    private final FloatingRateRepository floatingRateRepository;
    private final LoanRescheduleRequestRepository loanRescheduleRequestRepository;

    @Override
    public Loan execute(Loan loan) {
        try {
            ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
            if (!isRecalculationNecessary(loan)) {
                log.debug(
                        "Skip processing loan interest recalculation [{}] - Possible reasons: Loan is not active, Interest was already recalculated on this business date, Loan has no overdue installment, no missed disbursement and no floating rate change, Interest recalculation on past due is disabled on this loan",
                        loan.getId());
                return loan;
            }

            log.debug("Start processing loan interest recalculation [{}]", loan.getId());
            loan = loanWritePlatformService.recalculateInterest(loan);
            log.debug("End processing loan interest recalculation [{}]", loan.getId());
            return loan;
        } finally {
            ThreadLocalContextUtil.setActionContext(ActionContext.COB);
        }
    }

    private boolean isRecalculationNecessary(Loan loan) {
        if (!loan.getStatus().isActive() || loan.isNpa() || loan.isChargedOff()) {
            return false;
        }
        if (DateUtils.isEqualBusinessDate(loan.getInterestRecalculatedOn())) {
            return false;
        }
        return isBehindSchedule(loan) || isFloatingRateChanged(loan);
    }

    private boolean isBehindSchedule(Loan loan) {
        return LoanInterestRecalculationCalculator.isInterestBearingAndInterestRecalculationEnabled(
                loan.getLoanRepaymentScheduleDetail().getAnnualNominalInterestRate(), loan.isProgressiveSchedule(),
                loan.getLoanTermVariations(), loan.isInterestRecalculationEnabled())
                && !loan.getLoanInterestRecalculationDetails().disallowInterestCalculationOnPastDue()
                && (hasOverdueInstallment(loan) || hasMissedDisbursement(loan));
    }

    private boolean hasMissedDisbursement(Loan loan) {
        return loan.getDisbursementDetails().stream().anyMatch(detail -> !detail.isReversed() && detail.actualDisbursementDate() == null
                && detail.expectedDisbursementDate() != null && DateUtils.isBeforeBusinessDate(detail.expectedDisbursementDate()));
    }

    /**
     * Uses the same conditions as the job "Recalculate Interest For Loans": a rate period or a base lending rate period
     * that was added since the start of the day before the business date.
     */
    private boolean isFloatingRateChanged(Loan loan) {
        if (!Boolean.TRUE.equals(loan.getIsFloatingInterestRate())) {
            return false;
        }
        final LoanProductFloatingRates productRates = loan.getLoanProduct().getFloatingRates();
        if (productRates == null || productRates.getFloatingRate() == null || !productRates.getFloatingRate().isActive()) {
            return false;
        }
        final OffsetDateTime changedSince = DateUtils.getOffsetDateTimeOfTenantFromLocalDate(DateUtils.getBusinessLocalDate().minusDays(1));
        final List<FloatingRatePeriod> activePeriods = productRates.getFloatingRate().getFloatingRatePeriods().stream()
                .filter(FloatingRatePeriod::isActive).toList();
        final boolean changed = activePeriods.stream().anyMatch(period -> isAddedSince(period, changedSince))
                || isBaseLendingRateChanged(activePeriods, changedSince);
        return changed && !loanRescheduleRequestRepository.existsByLoanId(loan.getId());
    }

    private boolean isBaseLendingRateChanged(List<FloatingRatePeriod> activePeriods, OffsetDateTime changedSince) {
        final List<FloatingRatePeriod> differentialPeriods = activePeriods.stream()
                .filter(FloatingRatePeriod::isDifferentialToBaseLendingRate).toList();
        if (differentialPeriods.isEmpty()) {
            return false;
        }
        final FloatingRate baseLendingRate = floatingRateRepository.retrieveBaseLendingRate();
        return baseLendingRate != null && baseLendingRate.getFloatingRatePeriods().stream()
                .filter(basePeriod -> isAddedSince(basePeriod, changedSince)).anyMatch(basePeriod -> differentialPeriods.stream()
                        .anyMatch(period -> !DateUtils.isBefore(period.getFromDate(), basePeriod.getFromDate())));
    }

    private static boolean isAddedSince(FloatingRatePeriod period, OffsetDateTime changedSince) {
        return period.getCreatedDate().filter(createdDate -> !createdDate.isBefore(changedSince)).isPresent();
    }

    private boolean hasOverdueInstallment(Loan loan) {
        return loan.getRepaymentScheduleInstallments().stream()
                .anyMatch(installment -> DateUtils.isBeforeBusinessDate(installment.getDueDate()) && !installment.isObligationsMet());
    }

    @Override
    public String getEnumStyledName() {
        return "LOAN_INTEREST_RECALCULATION";
    }

    @Override
    public String getHumanReadableName() {
        return "Loan Interest Recalculation";
    }

}
