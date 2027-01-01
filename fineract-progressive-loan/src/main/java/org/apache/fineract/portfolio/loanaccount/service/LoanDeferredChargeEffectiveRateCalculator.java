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
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDisbursementDetails;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculationPeriod;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeEffectiveRatePlan.Period;
import org.apache.fineract.portfolio.loanproduct.calc.data.PlannedRepaymentPeriodData;

@Slf4j
@RequiredArgsConstructor
class LoanDeferredChargeEffectiveRateCalculator {

    private final LoanPlannedCashFlowReader plannedCashFlowReader;

    LoanDeferredChargeEffectiveRatePlan solve(final Loan loan, final LocalDate asOfDate, final List<LoanDeferredChargeBalance> balances,
            final boolean initialSolve) {
        final BigDecimal unrecognized = groupUnrecognized(balances);
        final List<PlannedRepaymentPeriodData> plannedPeriods = plannedCashFlowReader.retrievePlannedPeriods(loan, asOfDate);
        final BigDecimal carryingAmount = carryingAmount(loan, asOfDate, balances, unrecognized, plannedPeriods, initialSolve);
        return buildPlan(loan, asOfDate, carryingAmount, unrecognized, plannedPeriods);
    }

    LoanDeferredChargeEffectiveRatePlan planFromStored(final LoanEffectiveRateCalculation calculation) {
        final List<Period> periods = calculation.getPeriods().stream().map(this::toPeriod).toList();
        return new LoanDeferredChargeEffectiveRatePlan(calculation.getEffectiveRate(), calculation.getCarryingAmount(),
                calculation.getUnrecognizedAmount(), calculation.getAsOfDate(), periods);
    }

    BigDecimal groupRecognizable(final LoanDeferredChargeEffectiveRatePlan plan, final LocalDate exclusiveEnd,
            final MonetaryCurrency currency) {
        return plan.recognizedThrough(exclusiveEnd, currency, MoneyHelper.getMathContext());
    }

    BigDecimal groupDailyAmount(final LoanDeferredChargeEffectiveRatePlan plan, final LocalDate day, final MonetaryCurrency currency) {
        if (day == null) {
            return BigDecimal.ZERO;
        }
        final BigDecimal today = groupRecognizable(plan, day.plusDays(1), currency);
        final BigDecimal yesterday = day.isAfter(plan.asOfDate()) ? groupRecognizable(plan, day, currency) : BigDecimal.ZERO;
        return today.subtract(yesterday);
    }

    boolean hasSavedModel(final Loan loan) {
        return plannedCashFlowReader.hasSavedModel(loan);
    }

    BigDecimal initialCarryingAmount(final Loan loan, final LocalDate asOfDate, final List<LoanDeferredChargeBalance> balances) {
        BigDecimal carrying = grossDisbursedPrincipal(loan, asOfDate);
        carrying = carrying.subtract(downPaymentPrincipalDue(loan, asOfDate));
        for (final LoanDeferredChargeBalance balance : balances) {
            if (isEffectiveRate(balance) && !balance.isDeleted() && balance.getDate() != null
                    && DateUtils.isEqual(balance.getDate(), asOfDate)) {
                carrying = carrying.subtract(MathUtil.nullToZero(balance.getAmount()));
            }
        }
        return carrying;
    }

    private LoanDeferredChargeEffectiveRatePlan buildPlan(final Loan loan, final LocalDate asOfDate, final BigDecimal carryingAmount,
            final BigDecimal unrecognizedAmount, final List<PlannedRepaymentPeriodData> plannedPeriods) {
        if (unrecognizedAmount.signum() <= 0) {
            return new LoanDeferredChargeEffectiveRatePlan(null, carryingAmount, unrecognizedAmount, asOfDate, List.of());
        }
        if (plannedPeriods.isEmpty()) {
            return singleDayPlan(asOfDate, carryingAmount, unrecognizedAmount);
        }
        if (carryingAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return equalDailyPlan(loan, asOfDate, carryingAmount, unrecognizedAmount, plannedPeriods);
        }
        try {
            final List<BigDecimal> amounts = new ArrayList<>();
            final List<BigDecimal> yearFractions = new ArrayList<>();
            BigDecimal years = BigDecimal.ZERO;
            for (final PlannedRepaymentPeriodData period : plannedPeriods) {
                years = years.add(period.yearFraction(), MoneyHelper.getMathContext());
                amounts.add(period.cashFlow());
                yearFractions.add(years);
            }
            final BigDecimal rate = LoanDeferredChargeEffectiveRateSolver.solve(carryingAmount, amounts, yearFractions);
            return rollForward(loan, asOfDate, rate, carryingAmount, unrecognizedAmount, plannedPeriods);
        } catch (final GeneralPlatformDomainRuleException solveFailure) {
            log.warn("No effective rate for loan {} as of {}, equal daily amounts are used: {}", loan.getId(), asOfDate,
                    solveFailure.getDefaultUserMessage());
            return equalDailyPlan(loan, asOfDate, carryingAmount, unrecognizedAmount, plannedPeriods);
        }
    }

    /**
     * No installment is due after the date, so no days are left to divide the amount. The full amount is recognized at
     * once, as for FLAT.
     */
    private static LoanDeferredChargeEffectiveRatePlan singleDayPlan(final LocalDate asOfDate, final BigDecimal carryingAmount,
            final BigDecimal unrecognizedAmount) {
        return new LoanDeferredChargeEffectiveRatePlan(null, carryingAmount, unrecognizedAmount, asOfDate,
                List.of(new Period(asOfDate, asOfDate.plusDays(1), BigDecimal.ZERO, carryingAmount, unrecognizedAmount, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, unrecognizedAmount, BigDecimal.ZERO, BigDecimal.ZERO)));
    }

    private LoanDeferredChargeEffectiveRatePlan rollForward(final Loan loan, final LocalDate asOfDate, final BigDecimal rate,
            final BigDecimal carryingAmount, final BigDecimal unrecognizedAmount, final List<PlannedRepaymentPeriodData> plannedPeriods) {
        final MathContext mc = MoneyHelper.getMathContext();
        final MonetaryCurrency currency = loan.getCurrency();
        final List<Period> periods = new ArrayList<>();
        BigDecimal carrying = carryingAmount;
        BigDecimal unrecognized = unrecognizedAmount;
        for (int i = 0; i < plannedPeriods.size(); i++) {
            final PlannedRepaymentPeriodData planned = plannedPeriods.get(i);
            final boolean last = i == plannedPeriods.size() - 1;
            final BigDecimal eirIncome = Money.of(currency, carrying.multiply(
                    LoanDeferredChargeEffectiveRateSolver.growthFactor(rate, planned.yearFraction(), mc).subtract(BigDecimal.ONE, mc), mc))
                    .getAmount();
            BigDecimal amortization = BigDecimal.ZERO;
            if (unrecognized.signum() > 0) {
                amortization = last ? unrecognized : eirIncome.subtract(planned.interestEarned());
                amortization = Money.of(currency, amortization).getAmount();
                if (amortization.compareTo(unrecognized) > 0) {
                    amortization = unrecognized;
                }
                unrecognized = unrecognized.subtract(amortization);
                if (unrecognized.signum() < 0) {
                    unrecognized = BigDecimal.ZERO;
                }
            }
            final BigDecimal closing = last ? BigDecimal.ZERO : carrying.add(eirIncome).subtract(planned.cashFlow());
            periods.add(new Period(planned.fromDate(), planned.dueDate(), planned.yearFraction(), carrying, eirIncome,
                    planned.interestEarned(), planned.cashFlow(), planned.prepaidAmount(), amortization, closing, unrecognized));
            carrying = closing;
        }
        return new LoanDeferredChargeEffectiveRatePlan(rate, carryingAmount, unrecognizedAmount, asOfDate, periods);
    }

    private LoanDeferredChargeEffectiveRatePlan equalDailyPlan(final Loan loan, final LocalDate asOfDate, final BigDecimal carryingAmount,
            final BigDecimal unrecognizedAmount, final List<PlannedRepaymentPeriodData> plannedPeriods) {
        final MonetaryCurrency currency = loan.getCurrency();
        final LocalDate start = plannedPeriods.getFirst().fromDate();
        final LocalDate end = plannedPeriods.getLast().dueDate();
        final long totalDays = DateUtils.getDifferenceInDays(start, end);
        final List<Period> periods = new ArrayList<>();
        BigDecimal unrecognized = unrecognizedAmount;
        BigDecimal carrying = carryingAmount;
        for (int i = 0; i < plannedPeriods.size(); i++) {
            final PlannedRepaymentPeriodData planned = plannedPeriods.get(i);
            final long days = DateUtils.getDifferenceInDays(planned.fromDate(), planned.dueDate());
            final BigDecimal amortization = i == plannedPeriods.size() - 1 || totalDays <= 0 ? unrecognized
                    : Money.of(currency, unrecognizedAmount.multiply(BigDecimal.valueOf(days)).divide(BigDecimal.valueOf(totalDays),
                            MoneyHelper.getMathContext())).getAmount();
            unrecognized = unrecognized.subtract(amortization);
            if (unrecognized.signum() < 0) {
                unrecognized = BigDecimal.ZERO;
            }
            final BigDecimal eirIncome = amortization.add(planned.interestEarned());
            final BigDecimal opening = carrying;
            carrying = carrying.add(eirIncome).subtract(planned.cashFlow());
            periods.add(new Period(planned.fromDate(), planned.dueDate(), planned.yearFraction(), opening, eirIncome,
                    planned.interestEarned(), planned.cashFlow(), planned.prepaidAmount(), amortization, carrying, unrecognized));
        }
        return new LoanDeferredChargeEffectiveRatePlan(null, carryingAmount, unrecognizedAmount, asOfDate, periods);
    }

    private BigDecimal carryingAmount(final Loan loan, final LocalDate asOfDate, final List<LoanDeferredChargeBalance> balances,
            final BigDecimal unrecognized, final List<PlannedRepaymentPeriodData> plannedPeriods, final boolean initialSolve) {
        final LocalDate firstDisbursement = loan.getDisbursementDate();
        // N0 belongs to the first solve on the disbursement date. A later trigger on that same date is a recalculation.
        //
        // A solve for a past date uses the planned cash flows, because they can include later tranches.
        if (initialSolve && firstDisbursement != null && DateUtils.isEqual(asOfDate, firstDisbursement)
                && !DateUtils.isBeforeBusinessDate(asOfDate)) {
            return initialCarryingAmount(loan, asOfDate, balances);
        }
        BigDecimal carrying = unrecognized.negate();
        for (final PlannedRepaymentPeriodData period : plannedPeriods) {
            carrying = carrying.add(period.cashFlow()).subtract(period.interestEarned());
        }
        return carrying;
    }

    private Period toPeriod(final LoanEffectiveRateCalculationPeriod period) {
        return new Period(period.getFromDate(), period.getDueDate(), period.getYearFraction(), period.getCarryingAmount(),
                period.getEffectiveIncome(), period.getInterestEarned(), period.getCashFlow(), period.getPrepaidAmount(),
                period.getAmortizationAmount(), period.getCarryingAmount(), period.getUnrecognizedAmount());

    }

    private BigDecimal grossDisbursedPrincipal(final Loan loan, final LocalDate asOfDate) {
        if (loan.isMultiDisburmentLoan()) {
            BigDecimal total = BigDecimal.ZERO;
            for (final LoanDisbursementDetails detail : loan.getDisbursementDetails()) {
                if (detail.actualDisbursementDate() != null && DateUtils.isEqual(detail.actualDisbursementDate(), asOfDate)
                        && !detail.isReversed()) {
                    total = total.add(MathUtil.nullToZero(detail.getPrincipal()));
                }
            }
            if (total.compareTo(BigDecimal.ZERO) > 0) {
                return total;
            }
        }
        return MathUtil.nullToZero(loan.getPrincipal().getAmount());
    }

    private BigDecimal downPaymentPrincipalDue(final Loan loan, final LocalDate asOfDate) {
        BigDecimal total = BigDecimal.ZERO;
        for (final LoanRepaymentScheduleInstallment installment : loan.getRepaymentScheduleInstallments()) {
            if (installment.isDownPayment() && installment.getDueDate() != null && DateUtils.isEqual(installment.getDueDate(), asOfDate)) {
                total = total.add(MathUtil.nullToZero(installment.getPrincipal()));
            }
        }
        return total;
    }

    static BigDecimal groupUnrecognized(final List<LoanDeferredChargeBalance> balances) {
        return balances.stream().filter(LoanDeferredChargeEffectiveRateCalculator::isOpenEffectiveRate)
                .map(balance -> MathUtil.nullToZero(balance.getUnrecognizedAmount())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    static boolean isOpenEffectiveRate(final LoanDeferredChargeBalance balance) {
        return isEffectiveRate(balance) && !balance.isDeleted() && !balance.isClosed();
    }

    static boolean isEffectiveRate(final LoanDeferredChargeBalance balance) {
        return balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE;
    }
}
