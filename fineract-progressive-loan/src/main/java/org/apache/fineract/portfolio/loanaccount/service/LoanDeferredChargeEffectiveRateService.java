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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculation;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculationCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculationPeriod;
import org.apache.fineract.portfolio.loanaccount.domain.LoanEffectiveRateCalculationTrigger;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanEffectiveRateCalculationRepository;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeEffectiveRatePlan.Period;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class LoanDeferredChargeEffectiveRateService {

    private final LoanEffectiveRateCalculationRepository calculationRepository;
    private final LoanDeferredChargeBalanceRepository balanceRepository;
    private final LoanAmortizationAllocationMappingRepository mappingRepository;
    private final LoanAmortizationAllocationService amortizationAllocationService;
    private final LoanDeferredChargeEffectiveRateCalculator calculator;

    public LoanDeferredChargeEffectiveRateService(final LoanEffectiveRateCalculationRepository calculationRepository,
            final LoanDeferredChargeBalanceRepository balanceRepository,
            final LoanAmortizationAllocationMappingRepository mappingRepository,
            final LoanAmortizationAllocationService amortizationAllocationService, final LoanPlannedCashFlowReader plannedCashFlowReader) {
        this(calculationRepository, balanceRepository, mappingRepository, amortizationAllocationService,
                new LoanDeferredChargeEffectiveRateCalculator(plannedCashFlowReader));
    }

    /**
     * Solves the effective rate from {@code requestedDate} and stores the result. The recalculation is prospective
     * only, so a date in the past moves to the business date when income was booked, or a later solve was stored, after
     * it.
     */
    @Transactional
    public void solveAndStore(final Loan loan, final LocalDate requestedDate, final LoanEffectiveRateCalculationTrigger trigger) {
        if (loan == null || loan.getId() == null || requestedDate == null || !chargeAmortizationEnabled(loan)) {
            return;
        }
        final List<LoanDeferredChargeBalance> balances = openEffectiveRateBalances(loan.getId());
        if (balances.isEmpty() || isFullyRecognized(loan, balances)) {
            return;
        }
        final LoanEffectiveRateCalculation latest = calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(loan.getId())
                .orElse(null);
        final boolean initialSolve = latest == null;
        final LocalDate asOfDate = prospectiveDate(loan, requestedDate, balances, latest);
        final LoanDeferredChargeEffectiveRatePlan plan = calculator.solve(loan, asOfDate, balances, initialSolve);
        final LoanEffectiveRateCalculation stored = new LoanEffectiveRateCalculation();
        stored.setLoan(loan);
        stored.setAsOfDate(asOfDate);
        stored.setEffectiveRate(plan.rate());
        stored.setCarryingAmount(plan.carryingAmount());
        stored.setUnrecognizedAmount(plan.unrecognizedAmount());
        stored.setTriggerType(trigger);
        for (final Period period : plan.periods()) {
            final LoanEffectiveRateCalculationPeriod row = new LoanEffectiveRateCalculationPeriod();
            row.setFromDate(period.fromDate());
            row.setDueDate(period.dueDate());
            row.setYearFraction(period.periodLengthYears());
            row.setCashFlow(period.cashFlow());
            row.setPrepaidAmount(period.prepaidAmount());
            row.setInterestEarned(period.interestEarned());
            row.setEffectiveIncome(period.eirIncome());
            row.setAmortizationAmount(period.amortization());
            row.setCarryingAmount(period.openingCarryingAmount());
            row.setUnrecognizedAmount(period.unrecognizedAmount());
            stored.addPeriod(row);
        }
        for (final LoanDeferredChargeBalance balance : balances) {
            final LoanEffectiveRateCalculationCharge charge = new LoanEffectiveRateCalculationCharge();
            charge.setBalance(balance);
            charge.setDeferredAmount(deferredForSolve(balance));
            charge.setUnrecognizedAmount(MathUtil.nullToZero(balance.getUnrecognizedAmount()));
            stored.addCharge(charge);
        }
        calculationRepository.saveAndFlush(stored);
    }

    @Transactional
    public void ensureSolve(final Loan loan, final LocalDate asOfDate) {
        if (loan == null || loan.getId() == null) {
            return;
        }
        final LoanEffectiveRateCalculation latest = calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(loan.getId())
                .orElse(null);
        if (latest == null) {
            solveAndStore(loan, firstSolveDate(loan, asOfDate), LoanEffectiveRateCalculationTrigger.INITIAL);
            return;
        }
        if (hasSavedScheduleModel(loan) && isOutdated(loan, latest, openEffectiveRateBalances(loan.getId()))) {
            solveAndStore(loan, asOfDate != null ? asOfDate : firstSolveDate(loan, DateUtils.getBusinessLocalDate()),
                    LoanEffectiveRateCalculationTrigger.DEFERRED_CHARGE);
        }
    }

    public boolean hasOpenEffectiveRateBalances(final Long loanId) {
        return !openEffectiveRateBalances(loanId).isEmpty();
    }

    public boolean hasSavedScheduleModel(final Loan loan) {
        return calculator.hasSavedModel(loan);
    }

    public boolean isFullyRecognized(final Loan loan) {
        return loan != null && loan.getId() != null && isFullyRecognized(loan, openEffectiveRateBalances(loan.getId()));
    }

    @Transactional
    public Map<LoanDeferredChargeBalance, BigDecimal> recognizableTillDate(final Loan loan, final LocalDate exclusiveEnd,
            final LocalDate tillDate) {
        ensureSolve(loan, tillDate);
        final List<LoanDeferredChargeBalance> balances = openEffectiveRateBalances(loan.getId());
        final Map<LoanDeferredChargeBalance, BigDecimal> recognizable = new LinkedHashMap<>();
        if (balances.isEmpty()) {
            return recognizable;
        }
        final LoanEffectiveRateCalculation solve = applicableSolve(loan.getId(), tillDate);
        final LoanDeferredChargeEffectiveRatePlan plan = calculator.planFromStored(solve);
        final BigDecimal planRecognizable = exclusiveEnd == null || !exclusiveEnd.isAfter(solve.getAsOfDate()) ? BigDecimal.ZERO
                : calculator.groupRecognizable(plan, exclusiveEnd, loan.getCurrency());
        final Map<LoanDeferredChargeBalance, BigDecimal> planSplit = splitGroupAmount(balances, solve, planRecognizable,
                loan.getCurrency());
        for (final LoanDeferredChargeBalance balance : balances) {
            if (keepsReleasedIncome(loan, balance)) {
                recognizable.put(balance, alreadyAmortized(loan, balance));
                continue;
            }
            if (isReleasedAboveNetDeferred(loan, balance)) {
                recognizable.put(balance, netDeferred(balance));
                continue;
            }
            final BigDecimal recognized = recognizedAtSolve(loan, solve, balance).add(planSplit.getOrDefault(balance, BigDecimal.ZERO));
            recognizable.put(balance, recognized.min(netDeferred(balance)));
        }
        return recognizable;
    }

    public BigDecimal alreadyAmortized(final Loan loan, final LoanDeferredChargeBalance balance) {
        if (balance.getLoanTransaction() == null || balance.getLoanTransaction().getId() == null) {
            return BigDecimal.ZERO;
        }
        return MathUtil.nullToZero(
                amortizationAllocationService.calculateAlreadyAmortizedAmount(balance.getLoanTransaction().getId(), loan.getId()));
    }

    @Transactional(readOnly = true)
    public List<BigDecimal> projectedAmounts(final Loan loan, final LoanDeferredChargeBalance balance,
            final List<LoanRepaymentScheduleInstallment> installments) {
        final List<LoanDeferredChargeBalance> balances = openEffectiveRateBalances(loan.getId());
        if (balances.isEmpty()) {
            final List<BigDecimal> amounts = new ArrayList<>();
            for (int i = 0; i < installments.size(); i++) {
                amounts.add(BigDecimal.ZERO);
            }
            return amounts;
        }
        final List<SolvePlan> plans = plansForProjection(loan, balances, balance);
        final List<BigDecimal> chargeProjected = new ArrayList<>();
        for (int i = 0; i < installments.size(); i++) {
            chargeProjected.add(BigDecimal.ZERO);
        }
        BigDecimal projectedBefore = BigDecimal.ZERO;
        for (int i = 0; i < installments.size(); i++) {
            final LoanRepaymentScheduleInstallment installment = installments.get(i);
            if (installment.getFromDate() == null || installment.getDueDate() == null) {
                continue;
            }
            BigDecimal chargeAmount = BigDecimal.ZERO;
            for (LocalDate day = installment.getFromDate(); day.isBefore(installment.getDueDate()); day = day.plusDays(1)) {
                final BigDecimal dayAmount = projectedOn(day, loan, balance, balances, plans, projectedBefore);
                chargeAmount = chargeAmount.add(dayAmount);
                projectedBefore = projectedBefore.add(dayAmount);
            }
            chargeProjected.set(i, chargeAmount);
        }
        addAmountAfterLastInstallment(loan, balance, balances, installments, plans, chargeProjected);
        carryNegativeAmountsBackwards(chargeProjected);
        return chargeProjected;
    }

    /**
     * The amount of the plan for the day. On the day of a solve, the result also includes the income that was
     * recognized at that moment and is not in the earlier plans, for example from a charge-off.
     */
    private BigDecimal projectedOn(final LocalDate day, final Loan loan, final LoanDeferredChargeBalance balance,
            final List<LoanDeferredChargeBalance> balances, final List<SolvePlan> plans, final BigDecimal projectedBefore) {
        final SolvePlan solvePlan = planOn(plans, day);
        if (solvePlan == null) {
            return BigDecimal.ZERO;
        }
        final BigDecimal groupAmount = calculator.groupDailyAmount(solvePlan.plan(), day, loan.getCurrency());
        final BigDecimal amount = splitByShare(orderedBalances(balances), groupAmount,
                unrecognizedShares(balances, solvePlan.solve(), loan.getCurrency()), loan.getCurrency())
                .getOrDefault(balance, BigDecimal.ZERO);
        if (solvePlan.solve() == null || !DateUtils.isEqual(solvePlan.asOfDate(), day)) {
            return amount;
        }
        final BigDecimal recognizedAtSolve = solvePlan.solve().findCharge(balance)
                .map(LoanDeferredChargeEffectiveRateService::recognizedAmount).orElse(BigDecimal.ZERO);
        return amount.add(MathUtil.negativeToZero(recognizedAtSolve.subtract(projectedBefore)));
    }

    /**
     * A solve on or after the last due date recognizes the full amount on its own day. No installment includes that
     * day, so the last installment shows the amount.
     */
    private void addAmountAfterLastInstallment(final Loan loan, final LoanDeferredChargeBalance balance,
            final List<LoanDeferredChargeBalance> balances, final List<LoanRepaymentScheduleInstallment> installments,
            final List<SolvePlan> plans, final List<BigDecimal> chargeProjected) {
        final LocalDate lastDueDate = installments.stream().map(LoanRepaymentScheduleInstallment::getDueDate).filter(Objects::nonNull)
                .max(LocalDate::compareTo).orElse(null);
        if (lastDueDate == null) {
            return;
        }
        final int last = chargeProjected.size() - 1;
        plans.stream().map(SolvePlan::asOfDate).filter(asOfDate -> asOfDate != null && !DateUtils.isBefore(asOfDate, lastDueDate))
                .distinct().forEach(day -> {
                    final BigDecimal projectedBefore = chargeProjected.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                    chargeProjected.set(last,
                            chargeProjected.get(last).add(projectedOn(day, loan, balance, balances, plans, projectedBefore)));
                });
    }

    List<LoanDeferredChargeBalance> openEffectiveRateBalances(final Long loanId) {
        return balanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(loanId).stream()
                .filter(LoanDeferredChargeEffectiveRateCalculator::isOpenEffectiveRate).toList();
    }

    private LoanEffectiveRateCalculation applicableSolve(final Long loanId, final LocalDate tillDate) {
        return calculationRepository.findFirstByLoanIdAndAsOfDateLessThanEqualOrderByAsOfDateDescIdDesc(loanId, tillDate)
                .or(() -> calculationRepository.findFirstByLoanIdOrderByAsOfDateDescIdDesc(loanId)).orElseThrow();
    }

    /**
     * The stored amounts of the solve give the income recognized at that moment. The amortization dates alone do not: a
     * charge-off or a closure books income on the day of the solve, and an undo can remove income from before it. The
     * amount from the dates is larger when a COB run booked an earlier day after the solve.
     */
    private BigDecimal recognizedAtSolve(final Loan loan, final LoanEffectiveRateCalculation solve,
            final LoanDeferredChargeBalance balance) {
        final BigDecimal before = recognizedBefore(loan, balance, solve.getAsOfDate());
        return solve.findCharge(balance).map(LoanDeferredChargeEffectiveRateService::recognizedAmount).map(before::max).orElse(before);
    }

    private static BigDecimal recognizedAmount(final LoanEffectiveRateCalculationCharge charge) {
        return MathUtil.nullToZero(charge.getDeferredAmount()).subtract(MathUtil.nullToZero(charge.getUnrecognizedAmount()));
    }

    private BigDecimal recognizedBefore(final Loan loan, final LoanDeferredChargeBalance balance, final LocalDate asOfDate) {
        if (balance.getLoanTransaction() == null || balance.getLoanTransaction().getId() == null) {
            return BigDecimal.ZERO;
        }
        return mappingRepository
                .findNonReversedAmortizationMappingsByBaseTransactionAndLoan(balance.getLoanTransaction().getId(), loan.getId()).stream()
                .filter(mapping -> mapping.getAmortizationDate() != null && DateUtils.isBefore(mapping.getAmortizationDate(), asOfDate))
                .map(AmortizationAllocationMappingDTO::getRecognizedIncomeChange).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private LocalDate prospectiveDate(final Loan loan, final LocalDate requestedDate, final List<LoanDeferredChargeBalance> balances,
            final LoanEffectiveRateCalculation latest) {
        final LocalDate businessDate = DateUtils.getBusinessLocalDate();
        if (!DateUtils.isBefore(requestedDate, businessDate)) {
            return requestedDate;
        }
        final boolean laterSolve = latest != null && DateUtils.isAfter(latest.getAsOfDate(), requestedDate);
        return laterSolve || balances.stream().anyMatch(balance -> isAmortizedOnOrAfter(loan, balance, requestedDate)) ? businessDate
                : requestedDate;
    }

    private boolean isAmortizedOnOrAfter(final Loan loan, final LoanDeferredChargeBalance balance, final LocalDate date) {
        if (balance.getLoanTransaction() == null || balance.getLoanTransaction().getId() == null) {
            return false;
        }
        return mappingRepository
                .findNonReversedAmortizationMappingsByBaseTransactionAndLoan(balance.getLoanTransaction().getId(), loan.getId()).stream()
                .anyMatch(mapping -> mapping.getAmortizationDate() != null && !DateUtils.isBefore(mapping.getAmortizationDate(), date));
    }

    private LocalDate firstSolveDate(final Loan loan, final LocalDate asOfDate) {
        return openEffectiveRateBalances(loan.getId()).stream().map(LoanDeferredChargeBalance::getDate).filter(Objects::nonNull)
                .min(LocalDate::compareTo).orElse(loan.getDisbursementDate() != null ? loan.getDisbursementDate() : asOfDate);
    }

    boolean isEffectiveRateDeferredCharge(final LoanTransaction transaction) {
        if (transaction == null || transaction.getId() == null) {
            return false;
        }
        return balanceRepository.findByLoanTransactionId(transaction.getId())
                .filter(LoanDeferredChargeEffectiveRateCalculator::isEffectiveRate).isPresent();
    }

    private List<SolvePlan> plansForProjection(final Loan loan, final List<LoanDeferredChargeBalance> balances,
            final LoanDeferredChargeBalance balance) {
        final List<LoanEffectiveRateCalculation> solves = calculationRepository.findByLoanIdOrderByAsOfDateAscIdAsc(loan.getId());
        final List<SolvePlan> plans = new ArrayList<>();
        if (solves.isEmpty()) {
            final LocalDate asOfDate = firstSolveDate(loan, balance.getDate());
            plans.add(new SolvePlan(asOfDate, null, calculator.solve(loan, asOfDate, balances, true)));
            return plans;
        }
        for (final LoanEffectiveRateCalculation solve : solves) {
            plans.add(new SolvePlan(solve.getAsOfDate(), solve, calculator.planFromStored(solve)));
        }
        return plans;
    }

    private static SolvePlan planOn(final List<SolvePlan> plans, final LocalDate day) {
        SolvePlan plan = null;
        for (final SolvePlan solvePlan : plans) {
            if (solvePlan.asOfDate() != null && !day.isBefore(solvePlan.asOfDate())) {
                plan = solvePlan;
            }
        }
        return plan;
    }

    private Map<LoanDeferredChargeBalance, BigDecimal> splitGroupAmount(final List<LoanDeferredChargeBalance> balances,
            final LoanEffectiveRateCalculation solve, final BigDecimal groupAmount, final MonetaryCurrency currency) {
        return splitByShare(orderedBalances(balances), groupAmount, unrecognizedShares(balances, solve, currency), currency);
    }

    private Map<LoanDeferredChargeBalance, BigDecimal> splitByShare(final List<LoanDeferredChargeBalance> ordered,
            final BigDecimal groupAmount, final Map<LoanDeferredChargeBalance, BigDecimal> shares, final MonetaryCurrency currency) {
        final Map<LoanDeferredChargeBalance, BigDecimal> split = new LinkedHashMap<>();
        BigDecimal allocated = BigDecimal.ZERO;
        for (int i = 0; i < ordered.size(); i++) {
            final LoanDeferredChargeBalance balance = ordered.get(i);
            final boolean last = i == ordered.size() - 1;
            final BigDecimal amount = last ? groupAmount.subtract(allocated)
                    : Money.of(currency, groupAmount.multiply(shares.getOrDefault(balance, BigDecimal.ZERO))).getAmount();
            split.put(balance, amount);
            allocated = allocated.add(amount);
        }
        return split;
    }

    private Map<LoanDeferredChargeBalance, BigDecimal> unrecognizedShares(final List<LoanDeferredChargeBalance> balances,
            final LoanEffectiveRateCalculation solve, final MonetaryCurrency currency) {
        final Map<LoanDeferredChargeBalance, BigDecimal> shares = new LinkedHashMap<>();
        final Map<LoanDeferredChargeBalance, BigDecimal> unrecognized = new LinkedHashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        for (final LoanDeferredChargeBalance balance : balances) {
            final BigDecimal amount = storedUnrecognized(solve, balance);
            unrecognized.put(balance, amount);
            total = total.add(amount);
        }
        if (!MathUtil.isGreaterThanZero(total)) {
            for (final LoanDeferredChargeBalance balance : balances) {
                shares.put(balance, BigDecimal.ZERO);
            }
            return shares;
        }
        for (final LoanDeferredChargeBalance balance : balances) {
            shares.put(balance, unrecognized.get(balance).divide(total, MoneyHelper.getMathContext()));
        }
        return shares;
    }

    private BigDecimal storedUnrecognized(final LoanEffectiveRateCalculation solve, final LoanDeferredChargeBalance balance) {
        if (solve != null) {
            return solve.findCharge(balance).map(charge -> MathUtil.nullToZero(charge.getUnrecognizedAmount()))
                    .orElseGet(() -> MathUtil.nullToZero(balance.getUnrecognizedAmount()));
        }
        return MathUtil.nullToZero(balance.getUnrecognizedAmount());
    }

    private List<LoanDeferredChargeBalance> orderedBalances(final List<LoanDeferredChargeBalance> balances) {
        return balances.stream().sorted(Comparator.comparing(balance -> {
            final Long id = balance.getLoanCharge() == null ? null : balance.getLoanCharge().getId();
            return id == null ? Long.MAX_VALUE : id;
        })).toList();
    }

    private boolean isFullyRecognized(final Loan loan, final List<LoanDeferredChargeBalance> balances) {
        return !balances.isEmpty() && balances.stream().allMatch(balance -> isFullyRecognized(loan, balance));
    }

    /**
     * Sale, closure and full daily recognition leave unrecognized at 0 and recognize exactly the net deferred amount.
     * An earlier waive, charge adjustment or refund decreases that net amount, but does not change this. When already
     * amortized is above the net amount, a later waive or charge adjustment must reverse the excess.
     */
    public boolean keepsReleasedIncome(final Loan loan, final LoanDeferredChargeBalance balance) {
        if (!MathUtil.isZero(balance.getUnrecognizedAmount())) {
            return false;
        }
        return isFullyRecognized(loan, balance) || alreadyAmortized(loan, balance).compareTo(netDeferred(balance)) == 0;
    }

    private boolean isReleasedAboveNetDeferred(final Loan loan, final LoanDeferredChargeBalance balance) {
        return MathUtil.isZero(balance.getUnrecognizedAmount()) && alreadyAmortized(loan, balance).compareTo(netDeferred(balance)) > 0;
    }

    /**
     * An adjusted balance is not fully recognized here, because its new amounts must be stored for the projection.
     */
    private boolean isFullyRecognized(final Loan loan, final LoanDeferredChargeBalance balance) {
        return MathUtil.isZero(balance.getUnrecognizedAmount()) && MathUtil.isZero(MathUtil.nullToZero(balance.getAmountAdjustment()))
                && alreadyAmortized(loan, balance).compareTo(MathUtil.nullToZero(balance.getAmount())) >= 0;
    }

    /**
     * True when the open charges are not the ones that the solve used: a charge joined, a charge with unrecognized
     * income left, or the deferred amount of a charge changed. The amounts of a charged-off loan change with the
     * charge-off, and the undo of the charge-off changes them back.
     */
    private boolean isOutdated(final Loan loan, final LoanEffectiveRateCalculation solve, final List<LoanDeferredChargeBalance> balances) {
        if (balances.stream().anyMatch(balance -> solve.findCharge(balance).isEmpty())) {
            return true;
        }
        if (loan.isChargedOff()) {
            return false;
        }
        final Set<Long> openIds = balances.stream().map(LoanDeferredChargeBalance::getId).collect(Collectors.toSet());
        return solve.getCharges().stream().anyMatch(
                charge -> MathUtil.isGreaterThanZero(charge.getUnrecognizedAmount()) && !openIds.contains(charge.getBalance().getId()))
                || balances.stream()
                        .anyMatch(balance -> solve.findCharge(balance)
                                .filter(charge -> MathUtil.nullToZero(charge.getDeferredAmount()).compareTo(deferredForSolve(balance)) != 0)
                                .isPresent());
    }

    /**
     * The net deferred amount without the part that a charge-off released. The result minus the unrecognized amount is
     * the recognized income.
     */
    private static BigDecimal deferredForSolve(final LoanDeferredChargeBalance balance) {
        return MathUtil.subtract(netDeferred(balance), MathUtil.nullToZero(balance.getChargedOffAmount()));
    }

    private static BigDecimal netDeferred(final LoanDeferredChargeBalance balance) {
        return MathUtil.subtract(MathUtil.nullToZero(balance.getAmount()), MathUtil.nullToZero(balance.getAmountAdjustment()));
    }

    static void carryNegativeAmountsBackwards(final List<BigDecimal> amounts) {
        for (int i = amounts.size() - 1; i > 0; i--) {
            if (MathUtil.isLessThanZero(amounts.get(i))) {
                amounts.set(i - 1, amounts.get(i - 1).add(amounts.get(i)));
                amounts.set(i, BigDecimal.ZERO);
            }
        }
    }

    private record SolvePlan(LocalDate asOfDate, LoanEffectiveRateCalculation solve, LoanDeferredChargeEffectiveRatePlan plan) {
    }

    private static boolean chargeAmortizationEnabled(final Loan loan) {
        return loan.getLoanProductRelatedDetail() != null && loan.getLoanProductRelatedDetail().isEnableChargeAmortization();
    }
}
