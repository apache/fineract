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
package org.apache.fineract.portfolio.loanproduct.calc.data;

import static org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleProcessingWrapper.isInPeriod;
import static org.apache.fineract.portfolio.loanproduct.calc.data.LoanInterestScheduleModelModifiers.COPY;
import static org.apache.fineract.portfolio.loanproduct.calc.data.LoanInterestScheduleModelModifiers.EMI_RECALCULATION;
import static org.apache.fineract.portfolio.loanproduct.calc.data.LoanInterestScheduleModelModifiers.INTEREST_PAUSE_FOR_EMI_CALCULATION;
import static org.apache.fineract.portfolio.loanproduct.calc.data.LoanInterestScheduleModelModifiers.INTEREST_RECALCULATION_ENABLED;
import static org.apache.fineract.portfolio.loanproduct.calc.data.LoanInterestScheduleModelModifiers.PRINCIPAL_GRACE_LIFTED;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.apache.fineract.infrastructure.core.serialization.gson.JsonExclude;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.portfolio.common.domain.MonthlyDueDateResolver;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.SemiMonthlyDueDays;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.SemiMonthlyScheduleDates;
import org.apache.fineract.portfolio.loanproduct.domain.ILoanConfigurationDetails;

@Data
@Accessors(fluent = true)
@AllArgsConstructor
public class ProgressiveLoanInterestScheduleModel {

    private static final String modelVersion = "2";
    private final List<RepaymentPeriod> repaymentPeriods;
    private final TreeSet<InterestRate> interestRates;
    @JsonExclude
    private final ILoanConfigurationDetails loanProductRelatedDetail;
    private final Integer installmentAmountInMultiplesOf;
    @JsonExclude
    private final MathContext mc;
    @JsonExclude
    private final Money zero;
    private final Map<LoanInterestScheduleModelModifiers, Boolean> modifiers;

    @Setter
    private LocalDate lastOverdueBalanceChange;
    private List<OverdueBalanceCorrection> overdueCorrections = new ArrayList<>();

    public ProgressiveLoanInterestScheduleModel(final List<RepaymentPeriod> repaymentPeriods,
            final ILoanConfigurationDetails loanProductRelatedDetail, final Integer installmentAmountInMultiplesOf, final MathContext mc) {
        this.repaymentPeriods = new ArrayList<>(repaymentPeriods);
        this.interestRates = new TreeSet<>(Collections.reverseOrder());
        this.loanProductRelatedDetail = loanProductRelatedDetail;
        this.installmentAmountInMultiplesOf = installmentAmountInMultiplesOf;
        this.mc = mc;
        this.zero = Money.zero(loanProductRelatedDetail.getCurrencyData(), mc);
        final boolean interestPauseForEmiCalculation = loanProductRelatedDetail.getGraceOnInterestPayment() != null
                && loanProductRelatedDetail.getGraceOnInterestPayment() > 0;
        modifiers = new HashMap<>(Map.of(EMI_RECALCULATION, true, COPY, false, INTEREST_RECALCULATION_ENABLED,
                loanProductRelatedDetail.isInterestRecalculationEnabled(), INTEREST_PAUSE_FOR_EMI_CALCULATION,
                interestPauseForEmiCalculation));
    }

    private ProgressiveLoanInterestScheduleModel(final List<RepaymentPeriod> repaymentPeriods, final SortedSet<InterestRate> interestRates,
            final ILoanConfigurationDetails loanProductRelatedDetail, final Integer installmentAmountInMultiplesOf, final MathContext mc,
            final boolean isCopiedForCalculation) {
        this.mc = mc;
        this.repaymentPeriods = copyRepaymentPeriods(repaymentPeriods,
                (previousPeriod, repaymentPeriod) -> RepaymentPeriod.copy(previousPeriod, repaymentPeriod, mc));
        this.interestRates = new TreeSet<>(interestRates);
        this.loanProductRelatedDetail = loanProductRelatedDetail;
        this.installmentAmountInMultiplesOf = installmentAmountInMultiplesOf;
        this.zero = Money.zero(loanProductRelatedDetail.getCurrencyData(), mc);
        final boolean interestPauseForEmiCalculation = loanProductRelatedDetail.getGraceOnInterestPayment() != null
                && loanProductRelatedDetail.getGraceOnInterestPayment() > 0;
        modifiers = new HashMap<>(Map.of(EMI_RECALCULATION, true, COPY, isCopiedForCalculation, INTEREST_RECALCULATION_ENABLED,
                loanProductRelatedDetail.isInterestRecalculationEnabled(), INTEREST_PAUSE_FOR_EMI_CALCULATION,
                interestPauseForEmiCalculation));
    }

    public void recordOverdueCorrection(final LocalDate correctionDate, final Money amount, final LocalDate affectedRpDueDate) {
        overdueCorrections.add(new OverdueBalanceCorrection(correctionDate, amount, affectedRpDueDate));
    }

    public boolean hasOverdueCorrections() {
        return !overdueCorrections.isEmpty();
    }

    public boolean hasOverdueCorrectionsBeyondDate(final LocalDate targetDueDate) {
        return overdueCorrections.stream().anyMatch(oc -> oc.affectedRpDueDate().isAfter(targetDueDate));
    }

    public boolean hasOverdueCorrectionsOnDate(final LocalDate targetDueDate) {
        return overdueCorrections.stream().anyMatch(oc -> oc.affectedRpDueDate().isEqual(targetDueDate));
    }

    /**
     * Reverses recorded overdue corrections on the interest period holding them. A correction without such an interest
     * period is reversed by a balance change on its date. Corrections whose interest period was removed by
     * {@link #removeInterestPeriods(RepaymentPeriod, int)} have nothing left to reverse. Clears the correction
     * tracking.
     */
    public void reverseOverdueCorrections() {
        overdueCorrections.stream().filter(correction -> !correction.interestPeriodRemoved())
                .forEach(correction -> findInterestPeriodForOverdueCorrection(correction).ifPresentOrElse(
                        interestPeriod -> interestPeriod.addBalanceCorrectionAmount(correction.amount().negated()),
                        () -> changeOutstandingBalanceAndUpdateInterestPeriods(correction.correctionDate(), zero(),
                                correction.amount().negated(), zero())));
        overdueCorrections.clear();
        this.lastOverdueBalanceChange = null;
    }

    /**
     * Removes the interest periods of a repayment period from the given index and marks the overdue corrections
     * recorded on them as removed. Used when a calculation copy is truncated at a date.
     */
    public void removeInterestPeriods(final RepaymentPeriod repaymentPeriod, final int fromIndex) {
        final List<InterestPeriod> interestPeriods = repaymentPeriod.getInterestPeriods();
        final List<InterestPeriod> removedInterestPeriods = interestPeriods.subList(fromIndex, interestPeriods.size());
        if (removedInterestPeriods.isEmpty()) {
            return;
        }
        final Predicate<OverdueBalanceCorrection> isOnRemovedInterestPeriod = fromIndex == 0
                ? correction -> findRepaymentPeriodForOverdueCorrection(correction)
                        .filter(period -> isSameInstance(period, repaymentPeriod)).isPresent()
                : correction -> findInterestPeriodForOverdueCorrection(correction).filter(
                        interestPeriod -> removedInterestPeriods.stream().anyMatch(removed -> isSameInstance(removed, interestPeriod)))
                        .isPresent();
        overdueCorrections.replaceAll((final OverdueBalanceCorrection correction) -> !correction.interestPeriodRemoved()
                && isOnRemovedInterestPeriod.test(correction) ? correction.withInterestPeriodRemoved() : correction);
        removedInterestPeriods.clear();
    }

    public void truncateInterestPeriodDueDate(final InterestPeriod interestPeriod, final LocalDate dueDate) {
        overdueCorrections.replaceAll((final OverdueBalanceCorrection correction) -> {
            if (findInterestPeriodForOverdueCorrection(correction).filter(period -> isSameInstance(period, interestPeriod)).isEmpty()) {
                return correction;
            }
            return new OverdueBalanceCorrection(dueDate, correction.amount(), correction.affectedRpDueDate(),
                    interestPeriod.getRepaymentPeriod().getDueDate(), false);
        });
        interestPeriod.setDueDate(dueDate);
    }

    /**
     * Repayment and interest periods compare by value, but an overdue correction belongs to one period instance. Plain
     * JDK identity check: the embeddable schedule generator jar does not ship Guava.
     */
    @SuppressWarnings("ReferenceEquality")
    private static boolean isSameInstance(final Object first, final Object second) {
        return first == second;
    }

    private Optional<RepaymentPeriod> findRepaymentPeriodForOverdueCorrection(final OverdueBalanceCorrection correction) {
        if (correction.interestPeriodRemoved()) {
            return Optional.empty();
        }
        return Optional.ofNullable(correction.ownerRpDueDate())
                .map(dueDate -> repaymentPeriods.stream().filter(period -> period.getDueDate().isEqual(dueDate)).findFirst())
                .orElseGet(() -> findRepaymentPeriodForBalanceChange(correction.correctionDate()));
    }

    private Optional<InterestPeriod> findInterestPeriodForOverdueCorrection(final OverdueBalanceCorrection correction) {
        return findRepaymentPeriodForOverdueCorrection(correction)
                .flatMap((final RepaymentPeriod period) -> findInterestPeriodEndingOn(period, correction.correctionDate(),
                        isLastRepaymentPeriod(period) && correction.correctionDate().isEqual(period.getDueDate())));
    }

    public ProgressiveLoanInterestScheduleModel deepCopy(final MathContext mc) {
        final ProgressiveLoanInterestScheduleModel copy = new ProgressiveLoanInterestScheduleModel(repaymentPeriods, interestRates,
                loanProductRelatedDetail, installmentAmountInMultiplesOf, mc, false);
        copy.overdueCorrections = new ArrayList<>(this.overdueCorrections);
        copy.copyPrincipalGraceLiftFrom(this);
        return copy;
    }

    public ProgressiveLoanInterestScheduleModel copyWithoutPaidAmounts() {
        final List<RepaymentPeriod> repaymentPeriodCopies = copyRepaymentPeriods(repaymentPeriods,
                (previousPeriod, repaymentPeriod) -> RepaymentPeriod.copyWithoutPaidAmounts(previousPeriod, repaymentPeriod, mc));
        final ProgressiveLoanInterestScheduleModel copy = new ProgressiveLoanInterestScheduleModel(repaymentPeriodCopies, interestRates,
                loanProductRelatedDetail, installmentAmountInMultiplesOf, mc, true);
        copy.copyPrincipalGraceLiftFrom(this);
        return copy;
    }

    /**
     * Re-amortization and re-aging replace principal grace. Later recalculations must not rebuild it from the product
     * grace setting.
     */
    public void liftPrincipalGrace() {
        modifiers.put(PRINCIPAL_GRACE_LIFTED, true);
    }

    public boolean isPrincipalGraceLifted() {
        return Boolean.TRUE.equals(modifiers.get(PRINCIPAL_GRACE_LIFTED));
    }

    private void copyPrincipalGraceLiftFrom(final ProgressiveLoanInterestScheduleModel source) {
        modifiers.put(PRINCIPAL_GRACE_LIFTED, source.isPrincipalGraceLifted());
    }

    private List<RepaymentPeriod> copyRepaymentPeriods(final List<RepaymentPeriod> repaymentPeriods,
            final BiFunction<RepaymentPeriod, RepaymentPeriod, RepaymentPeriod> repaymentCopyFunction) {
        final List<RepaymentPeriod> repaymentCopies = new ArrayList<>(repaymentPeriods.size());
        RepaymentPeriod previousPeriod = null;
        for (RepaymentPeriod repaymentPeriod : repaymentPeriods) {
            RepaymentPeriod currentPeriod = repaymentCopyFunction.apply(previousPeriod, repaymentPeriod);
            previousPeriod = currentPeriod;
            repaymentCopies.add(currentPeriod);
        }
        return repaymentCopies;
    }

    public BigDecimal getInterestRate(final LocalDate effectiveDate) {
        return interestRates.isEmpty() ? loanProductRelatedDetail.getAnnualNominalInterestRate() : findInterestRate(effectiveDate);
    }

    private BigDecimal findInterestRate(final LocalDate effectiveDate) {
        return interestRates.stream() //
                .filter(ir -> !DateUtils.isAfter(ir.effectiveFrom(), effectiveDate)) //
                .map(InterestRate::interestRate) //
                .findFirst() //
                .orElse(loanProductRelatedDetail.getAnnualNominalInterestRate()); //
    }

    public void addInterestRate(final LocalDate newInterestEffectiveDate, final BigDecimal newInterestRate) {
        interestRates.add(new InterestRate(newInterestEffectiveDate, newInterestRate));
    }

    public Optional<RepaymentPeriod> findRepaymentPeriodByFromAndDueDate(final LocalDate repaymentPeriodFromDate,
            final LocalDate repaymentPeriodDueDate) {
        if (repaymentPeriodDueDate == null) {
            return Optional.empty();
        }
        // Exact match first
        Optional<RepaymentPeriod> result = repaymentPeriods.stream()
                .filter(rp -> DateUtils.isEqual(rp.getFromDate(), repaymentPeriodFromDate)
                        && DateUtils.isEqual(rp.getDueDate(), repaymentPeriodDueDate))
                .findFirst();
        if (result.isEmpty()) {
            // Fallback: find a period that encompasses the requested date range
            // This handles collapsed stub periods where multiple periods were merged into one
            result = repaymentPeriods.stream().filter(rp -> !DateUtils.isAfter(rp.getFromDate(), repaymentPeriodFromDate)
                    && !DateUtils.isBefore(rp.getDueDate(), repaymentPeriodDueDate)).findFirst();
        }
        return result;
    }

    public List<RepaymentPeriod> getRelatedRepaymentPeriods(final LocalDate calculateFromRepaymentPeriodDueDate) {
        if (calculateFromRepaymentPeriodDueDate == null) {
            return repaymentPeriods;
        }
        return repaymentPeriods.stream()//
                .filter(period -> !DateUtils.isBefore(period.getDueDate(), calculateFromRepaymentPeriodDueDate))//
                .toList();//
    }

    public int getLoanTermInDays() {
        if (repaymentPeriods.isEmpty()) {
            return 0;
        }
        final RepaymentPeriod firstPeriod = repaymentPeriods.getFirst();
        final RepaymentPeriod lastPeriod = repaymentPeriods.size() > 1 ? getLastRepaymentPeriod() : firstPeriod;
        return DateUtils.getExactDifferenceInDays(firstPeriod.getFromDate(), lastPeriod.getDueDate());
    }

    public LocalDate getStartDate() {
        return !repaymentPeriods.isEmpty() ? repaymentPeriods.getFirst().getFromDate() : null;
    }

    public LocalDate getMaturityDate() {
        return !repaymentPeriods.isEmpty() ? getLastRepaymentPeriod().getDueDate() : null;
    }

    public Optional<RepaymentPeriod> changeOutstandingBalanceAndUpdateInterestPeriods(final LocalDate balanceChangeDate,
            final Money disbursedAmount, final Money correctionAmount, final Money capitalizedIncomePrincipal) {
        return findRepaymentPeriodForBalanceChange(balanceChangeDate).stream()//
                .peek(updateInterestPeriodOnRepaymentPeriod(balanceChangeDate, disbursedAmount, correctionAmount,
                        capitalizedIncomePrincipal))//
                .findFirst();//
    }

    public Optional<RepaymentPeriod> updateInterestPeriodsForInterestPause(final LocalDate fromDate, final LocalDate endDate) {
        if (fromDate == null || endDate == null) {
            return Optional.empty();
        }

        final List<RepaymentPeriod> affectedPeriods = repaymentPeriods.stream()//
                .filter(period -> period.getFromDate().isBefore(endDate) && !period.getDueDate().isBefore(fromDate))//
                .toList();
        affectedPeriods.forEach(period -> insertInterestPausePeriods(period, fromDate, endDate));

        return affectedPeriods.stream().findFirst();
    }

    public Optional<RepaymentPeriod> findRepaymentPeriodForBalanceChange(final LocalDate balanceChangeDate) {
        if (balanceChangeDate == null) {
            return Optional.empty();
        }
        return repaymentPeriods.stream()//
                .filter(period -> isInPeriod(balanceChangeDate, period.getFromDate(), period.getDueDate(), period.isFirstRepaymentPeriod()))//
                .findFirst();
    }

    /**
     * The interest that the periods up to and including the given period calculated, but that is already paid on a
     * later period. The later period contains this interest, see
     * {@link RepaymentPeriod#getInterestMovedToOtherPeriod()}.
     */
    public Money getInterestMovedToLaterPeriods(final RepaymentPeriod repaymentPeriod) {
        final int index = repaymentPeriods.indexOf(repaymentPeriod);
        final Money moved = repaymentPeriods.subList(0, index + 1).stream().map(RepaymentPeriod::getInterestMovedToOtherPeriod)
                .filter(Money::isGreaterThanZero).reduce(zero(), Money::add);
        final Money received = repaymentPeriods.subList(index + 1, repaymentPeriods.size()).stream()
                .map(RepaymentPeriod::getInterestMovedToOtherPeriod).filter(Money::isLessThanZero).map(Money::negated)
                .reduce(zero(), Money::add);
        return MathUtil.min(moved, received, false);
    }

    /**
     * Removes the periods after the given period. The interest that is already paid on a removed period returns to the
     * given period, because the paid amounts of the removed periods also move there.
     */
    public void removeRepaymentPeriodsAfter(final RepaymentPeriod repaymentPeriod) {
        final Money returnedInterest = getInterestMovedToLaterPeriods(repaymentPeriod);
        repaymentPeriod.setInterestMovedToOtherPeriod(repaymentPeriod.getInterestMovedToOtherPeriod().minus(returnedInterest, mc));
        repaymentPeriods.subList(repaymentPeriods.indexOf(repaymentPeriod) + 1, repaymentPeriods.size()).clear();
    }

    private Consumer<RepaymentPeriod> updateInterestPeriodOnRepaymentPeriod(final LocalDate balanceChangeDate, final Money disbursedAmount,
            final Money correctionAmount, final Money capitalizedIncomePrincipal) {
        return repaymentPeriod -> {
            final boolean isChangeOnMaturityDate = isLastRepaymentPeriod(repaymentPeriod)
                    && balanceChangeDate.isEqual(repaymentPeriod.getDueDate());
            final Optional<InterestPeriod> interestPeriodOptional = findInterestPeriodForBalanceChange(repaymentPeriod, balanceChangeDate,
                    isChangeOnMaturityDate);
            if (interestPeriodOptional.isPresent()) {
                interestPeriodOptional.get().addDisbursementAmount(disbursedAmount);
                interestPeriodOptional.get().addCapitalizedIncomePrincipalAmount(capitalizedIncomePrincipal);
                interestPeriodOptional.get().addBalanceCorrectionAmount(correctionAmount);
            } else {
                insertInterestPeriod(repaymentPeriod, balanceChangeDate, disbursedAmount, correctionAmount, capitalizedIncomePrincipal);
            }
        };
    }

    private Optional<InterestPeriod> findInterestPeriodForBalanceChange(final RepaymentPeriod repaymentPeriod,
            final LocalDate balanceChangeDate, final boolean isChangeOnMaturityDate) {
        if (repaymentPeriod == null || balanceChangeDate == null) {
            return Optional.empty();
        }
        // We want to create a 0 length interest period (if not existed yet) for any credit activity occurs on maturity
        // date
        if (isChangeOnMaturityDate) {
            var lastInterestPeriod = repaymentPeriod.getLastInterestPeriod();
            return lastInterestPeriod.getLength() == 0 ? Optional.of(lastInterestPeriod) : Optional.empty();
        }
        return findInterestPeriodEndingOn(repaymentPeriod, balanceChangeDate, false);
    }

    private Optional<InterestPeriod> findInterestPeriodEndingOn(final RepaymentPeriod repaymentPeriod, final LocalDate dueDate,
            final boolean lastMatch) {
        final List<InterestPeriod> interestPeriods = lastMatch ? repaymentPeriod.getInterestPeriods().reversed()
                : repaymentPeriod.getInterestPeriods();
        return interestPeriods.stream().filter((final InterestPeriod interestPeriod) -> dueDate.isEqual(interestPeriod.getDueDate()))
                .findFirst();
    }

    void insertInterestPeriod(final RepaymentPeriod repaymentPeriod, final LocalDate balanceChangeDate, final Money disbursedAmount,
            final Money correctionAmount, Money capitalizedIncomePrincipal) {
        final InterestPeriod previousInterestPeriod = findPreviousInterestPeriod(repaymentPeriod, balanceChangeDate);
        final LocalDate originalDueDate = previousInterestPeriod.getDueDate();
        final LocalDate newDueDate = calculateNewDueDate(previousInterestPeriod, balanceChangeDate);
        final boolean isPaused = previousInterestPeriod.isPaused();

        previousInterestPeriod.setDueDate(newDueDate);
        previousInterestPeriod.addDisbursementAmount(disbursedAmount);
        previousInterestPeriod.addCapitalizedIncomePrincipalAmount(capitalizedIncomePrincipal);
        previousInterestPeriod.addBalanceCorrectionAmount(correctionAmount);

        final InterestPeriod interestPeriod = InterestPeriod.withEmptyAmounts(repaymentPeriod, newDueDate, originalDueDate, isPaused);
        final List<InterestPeriod> interestPeriods = repaymentPeriod.getInterestPeriods();
        final int previousIndex = interestPeriods.indexOf(previousInterestPeriod);
        interestPeriods.add(previousIndex + 1, interestPeriod);
    }

    private void insertInterestPausePeriodsByAdjustedDates(final RepaymentPeriod repaymentPeriod, final LocalDate pauseStart,
            final LocalDate pauseEnd) {
        boolean hasStartInterestPeriod = repaymentPeriod.getInterestPeriods().stream().filter(ip -> ip.getFromDate().isEqual(pauseStart))
                .findFirst().isPresent();
        if (!hasStartInterestPeriod) {
            insertInterestPeriod(repaymentPeriod, pauseStart, repaymentPeriod.getZero(), repaymentPeriod.getZero(),
                    repaymentPeriod.getZero());
        }
        boolean hasEndInterestPeriod = repaymentPeriod.getInterestPeriods().stream().filter(ip -> ip.getDueDate().isEqual(pauseEnd))
                .findFirst().isPresent();
        if (!hasEndInterestPeriod) {
            insertInterestPeriod(repaymentPeriod, pauseEnd, repaymentPeriod.getZero(), repaymentPeriod.getZero(),
                    repaymentPeriod.getZero());
        }
        repaymentPeriod.getInterestPeriods().stream()
                .filter(ip -> !ip.getFromDate().isBefore(pauseStart) && !ip.getDueDate().isAfter(pauseEnd))
                .forEach(ip -> ip.setPaused(true));
    }

    private void insertInterestPausePeriods(final RepaymentPeriod repaymentPeriod, final LocalDate pauseStart, final LocalDate pauseEnd) {
        final LocalDate effectivePauseStart = pauseStart.minusDays(1);

        final LocalDate finalPauseStart = effectivePauseStart.isBefore(repaymentPeriod.getFromDate()) ? repaymentPeriod.getFromDate()
                : effectivePauseStart;
        final LocalDate finalPauseEnd = pauseEnd.isAfter(repaymentPeriod.getDueDate()) ? repaymentPeriod.getDueDate() : pauseEnd;

        insertInterestPausePeriodsByAdjustedDates(repaymentPeriod, finalPauseStart, finalPauseEnd);
    }

    private InterestPeriod findPreviousInterestPeriod(final RepaymentPeriod repaymentPeriod, final LocalDate date) {
        return repaymentPeriod.getInterestPeriods().stream().filter(ip -> date.isAfter(ip.getFromDate()) && !date.isAfter(ip.getDueDate()))
                .reduce((first, second) -> second).orElse(repaymentPeriod.getInterestPeriods().getFirst());
    }

    /**
     * Gives back the total due interest amount in the whole repayment schedule. Also includes credited interest amount.
     */
    public Money getTotalDueInterest() {
        return MathUtil.negativeToZero(repaymentPeriods().stream().map(RepaymentPeriod::getDueInterest).reduce(zero(), Money::plus), mc);
    }

    /**
     * Gives back the total due principal amount in the whole repayment schedule based on disbursements. Do not contain
     * credited principal amount.
     */
    public Money getTotalDuePrincipal() {
        return MathUtil.negativeToZero(repaymentPeriods.stream().map(RepaymentPeriod::getCreditedAmounts).reduce(zero(), Money::plus), mc);
    }

    /**
     * Gives back the total paid interest amount in the whole repayment schedule.
     */
    public Money getTotalPaidInterest() {
        return MathUtil.negativeToZero(repaymentPeriods().stream().map(RepaymentPeriod::getPaidInterest).reduce(zero, Money::plus), mc);
    }

    /**
     * Gives back the total paid principal amount in the whole repayment schedule.
     */
    public Money getTotalPaidPrincipal() {
        return MathUtil.negativeToZero(repaymentPeriods().stream().map(RepaymentPeriod::getPaidPrincipal).reduce(zero, Money::plus), mc);
    }

    /**
     * Gives back the total credited principal amount in the whole repayment schedule.
     */
    public Money getTotalCreditedPrincipal() {
        return MathUtil.negativeToZero(repaymentPeriods().stream().map(RepaymentPeriod::getCreditedPrincipal).reduce(zero, Money::plus),
                mc);
    }

    public Money getTotalOutstandingPrincipal() {
        return MathUtil.negativeToZero(getTotalDuePrincipal().minus(getTotalPaidPrincipal()));
    }

    public Optional<RepaymentPeriod> findRepaymentPeriod(@NotNull LocalDate transactionDate) {
        return repaymentPeriods.stream() //
                .filter(period -> isInPeriod(transactionDate, period.getFromDate(), period.getDueDate(), period.isFirstRepaymentPeriod()))//
                .findFirst();
    }

    /**
     * Check if there is a disbursement in the model.
     */
    public boolean isEmpty() {
        return repaymentPeriods.stream() //
                .filter(rp -> !rp.getEmi().isZero()) //
                .findFirst() //
                .isEmpty(); //
    }

    @NotNull
    public RepaymentPeriod getLastRepaymentPeriod() {
        return repaymentPeriods.getLast();
    }

    public boolean isLastRepaymentPeriod(@NotNull RepaymentPeriod repaymentPeriod) {
        return getLastRepaymentPeriod().equals(repaymentPeriod);
    }

    /**
     * This method gives you repayment pairs to copy attributes.
     *
     * @param periodFromDueDate
     *            Copy from this due periods.
     * @param copyFromPeriods
     *            Copy source
     * @param copyConsumer
     *            Consumer to copy attributes. Params: (from, to)
     */
    public void copyPeriodsFrom(final LocalDate periodFromDueDate, List<RepaymentPeriod> copyFromPeriods,
            BiConsumer<RepaymentPeriod, RepaymentPeriod> copyConsumer) {
        if (copyFromPeriods.isEmpty()) {
            return;
        }
        final Iterator<RepaymentPeriod> actualIterator = repaymentPeriods.iterator();
        final Iterator<RepaymentPeriod> copyFromIterator = copyFromPeriods.iterator();
        while (actualIterator.hasNext()) {
            final RepaymentPeriod copyFromPeriod = copyFromIterator.next();
            RepaymentPeriod actualPeriod = actualIterator.next();
            while (actualIterator.hasNext() && !copyFromPeriod.getDueDate().isEqual(actualPeriod.getDueDate())) {
                actualPeriod = actualIterator.next();
            }
            if (!actualPeriod.getDueDate().isBefore(periodFromDueDate)) {
                copyConsumer.accept(copyFromPeriod, actualPeriod);
            }
        }
    }

    private LocalDate calculateNewDueDate(final InterestPeriod previousInterestPeriod, final LocalDate date) {
        return date.isBefore(previousInterestPeriod.getFromDate()) ? previousInterestPeriod.getFromDate()
                : date.isAfter(previousInterestPeriod.getDueDate()) ? previousInterestPeriod.getDueDate() : date;
    }

    public void disableEMIRecalculation() {
        this.modifiers.put(EMI_RECALCULATION, false);
    }

    public boolean isEMIRecalculationEnabled() {
        return this.modifiers.get(EMI_RECALCULATION);
    }

    public boolean isCopy() {
        return this.modifiers.get(COPY);
    }

    public boolean isInterestPauseForEmiCalculationEnabled() {
        return this.modifiers.get(INTEREST_PAUSE_FOR_EMI_CALCULATION);
    }

    public Function<Long, LocalDate> resolveRepaymentPeriodLengthGeneratorFunction(final LocalDate instance) {
        return switch (loanProductRelatedDetail.getRepaymentPeriodFrequencyType()) {
            case MONTHS ->
                months -> MonthlyDueDateResolver.plusMonths(instance, months, loanProductRelatedDetail.getMonthEndDueDateStrategy());
            case WEEKS -> instance::plusWeeks;
            case DAYS -> instance::plusDays;
            case SEMI_MONTHLY -> {
                final SemiMonthlyDueDays dueDays = loanProductRelatedDetail.semiMonthlyDueDays();
                yield periods -> SemiMonthlyScheduleDates.plusPeriods(instance, periods, dueDays);
            }
            default -> throw new UnsupportedOperationException();
        };
    }

    public static String getModelVersion() {
        return modelVersion;
    }

}
