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
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.charge.exception.LoanChargeNotFoundException;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeAmortizationPeriod;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeCombinedAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeDetails;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeSummaryTotals;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.service.LoanDeferredChargeFlatRecognition.WindowState;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class LoanDeferredChargeReadPlatformServiceImpl implements LoanDeferredChargeReadPlatformService {

    private final LoanRepositoryWrapper loanRepository;
    private final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    private final LoanChargeRepository loanChargeRepository;
    private final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;
    private final LoanDeferredChargeEffectiveRateService loanDeferredChargeEffectiveRateService;

    @Override
    @Transactional(readOnly = true)
    public List<LoanDeferredChargeDetails> retrieveDeferredCharges(final Long loanId) {
        requireLoanWithChargeAmortization(loanId);
        return loanDeferredChargeBalanceRepository.findAllByLoanIdAndDeletedFalseAndClosedFalse(loanId).stream().map(this::toDetails)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LoanDeferredChargeAmortizationSchedule retrieveAmortizationSchedule(final Long loanId, final Long loanChargeId) {
        final Loan loan = requireLoanWithChargeAmortization(loanId);
        return buildAmortizationSchedule(loan, loanChargeId, () -> new LoanChargeNotFoundException(loanChargeId, loanId));
    }

    @Override
    @Transactional(readOnly = true)
    public LoanDeferredChargeAmortizationSchedule retrieveAmortizationSchedule(final Long loanId, final ExternalId loanChargeExternalId) {
        final Loan loan = requireLoanWithChargeAmortization(loanId);
        final Long loanChargeId = loanChargeRepository.findIdByExternalIdAndLoanId(loanChargeExternalId, loanId)
                .orElseThrow(() -> new LoanChargeNotFoundException(loanChargeExternalId));
        return buildAmortizationSchedule(loan, loanChargeId, () -> new LoanChargeNotFoundException(loanChargeExternalId));
    }

    /**
     * The balance is read by loan and charge. An unknown charge, a charge of another loan and a charge without an open
     * balance give the same error, so the response does not show whether the charge exists on another loan.
     */
    private LoanDeferredChargeAmortizationSchedule buildAmortizationSchedule(final Loan loan, final Long loanChargeId,
            final Supplier<LoanChargeNotFoundException> notFound) {
        final LoanDeferredChargeBalance balance = loanDeferredChargeBalanceRepository
                .findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(loan.getId(), loanChargeId).orElseThrow(notFound);
        return new LoanDeferredChargeAmortizationSchedule(loanChargeId, buildPeriods(loan, List.of(balance)));
    }

    @Override
    @Transactional(readOnly = true)
    public LoanDeferredChargeCombinedAmortizationSchedule retrieveCombinedAmortizationSchedule(final Long loanId) {
        final Loan loan = requireLoanWithChargeAmortization(loanId);
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(loanId);
        return new LoanDeferredChargeCombinedAmortizationSchedule(buildPeriods(loan, balances));
    }

    @Override
    @Transactional(readOnly = true)
    public LoanDeferredChargeSummaryTotals retrieveSummaryTotals(final Loan loan) {
        if (loan == null || loan.getLoanProductRelatedDetail() == null
                || !loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
            return LoanDeferredChargeSummaryTotals.zeros();
        }
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal recognized = BigDecimal.ZERO;
        BigDecimal unrecognized = BigDecimal.ZERO;
        for (final LoanDeferredChargeBalance balance : loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(Objects.requireNonNull(loan.getId()))) {
            total = total.add(Objects.requireNonNull(balance.getAmount()));
            recognized = recognized.add(recognizedAmount(balance));
            unrecognized = unrecognized.add(MathUtil.nullToZero(balance.getUnrecognizedAmount()));
        }
        return new LoanDeferredChargeSummaryTotals(total, recognized, unrecognized);
    }

    private Loan requireLoanWithChargeAmortization(final Long loanId) {
        final Loan loan = loanRepository.findOneWithNotFoundDetection(loanId, true);
        if (!loan.getLoanProductRelatedDetail().isEnableChargeAmortization()) {
            throw new GeneralPlatformDomainRuleException("error.msg.loan.is.not.enabled.charge.amortization",
                    "Loan: " + loanId + " is not enabled Charge Amortization feature", loanId);
        }
        return loan;
    }

    private LoanDeferredChargeDetails toDetails(final LoanDeferredChargeBalance balance) {
        final LoanCharge loanCharge = Objects.requireNonNull(balance.getLoanCharge());
        return new LoanDeferredChargeDetails(loanCharge.getId(), balance.getAmount(), MathUtil.nullToZero(balance.getAmountAdjustment()),
                recognizedAmount(balance), MathUtil.nullToZero(balance.getUnrecognizedAmount()),
                MathUtil.nullToZero(balance.getChargedOffAmount()), balance.getDate(), balance.getWindowEndDate(),
                balance.getPeriodType() == null ? null : balance.getPeriodType().name(), loanCharge.getAmortizationDays(),
                balance.getCalculationType() == null ? null : balance.getCalculationType().name(),
                balance.getIncomeType() == null ? null : balance.getIncomeType().name());
    }

    static BigDecimal recognizedAmount(final LoanDeferredChargeBalance balance) {
        return Objects.requireNonNull(balance.getAmount()).subtract(MathUtil.nullToZero(balance.getUnrecognizedAmount()))
                .subtract(MathUtil.nullToZero(balance.getAmountAdjustment())).subtract(MathUtil.nullToZero(balance.getChargedOffAmount()));
    }

    private List<LoanDeferredChargeAmortizationPeriod> buildPeriods(final Loan loan, final List<LoanDeferredChargeBalance> balances) {
        final List<LoanRepaymentScheduleInstallment> installments = Objects
                .requireNonNull(loan.getRepaymentScheduleInstallments()).stream().sorted(Comparator
                        .comparing(LoanRepaymentScheduleInstallment::getInstallmentNumber, Comparator.nullsLast(Integer::compareTo)))
                .toList();
        final List<BigDecimal> projected = new ArrayList<>();
        final List<BigDecimal> actual = new ArrayList<>();
        for (int i = 0; i < installments.size(); i++) {
            projected.add(BigDecimal.ZERO);
            actual.add(BigDecimal.ZERO);
        }
        for (final LoanDeferredChargeBalance balance : balances) {
            addChargeAmounts(loan, balance, installments, projected, actual);
        }
        final List<LoanDeferredChargeAmortizationPeriod> periods = new ArrayList<>();
        for (int i = 0; i < installments.size(); i++) {
            final LoanRepaymentScheduleInstallment installment = installments.get(i);
            periods.add(new LoanDeferredChargeAmortizationPeriod(installment.getInstallmentNumber(), installment.getFromDate(),
                    installment.getDueDate(), projected.get(i), actual.get(i)));
        }
        return periods;
    }

    private void addChargeAmounts(final Loan loan, final LoanDeferredChargeBalance balance,
            final List<LoanRepaymentScheduleInstallment> installments, final List<BigDecimal> projected, final List<BigDecimal> actual) {
        final LoanTransaction deferredCharge = balance.getLoanTransaction();
        final Long loanId = Objects.requireNonNull(loan.getId());
        final List<BigDecimal> chargeActual = zeroAmounts(installments.size());
        final List<AmortizationAllocationMappingDTO> mappings = deferredCharge == null ? List.of()
                : loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(
                        Objects.requireNonNull(deferredCharge.getId()), loanId);
        for (final AmortizationAllocationMappingDTO mapping : mappings) {
            final int index = installmentIndexForDate(installments, mapping.getAmortizationDate());
            if (index < 0) {
                continue;
            }
            chargeActual.set(index, chargeActual.get(index).add(mapping.getRecognizedIncomeChange()));
        }
        LoanDeferredChargeEffectiveRateService.carryNegativeAmountsBackwards(chargeActual);

        // Plan uses the contractual window and the current installment rows, or the stored remaining / days-left split
        // after a window-end change. Full recognition keeps that stored split so projected history does not restate.
        // Adjustments are not fed into the FLAT split: that split can make a later period negative. The stored
        // adjustment is taken from the last period backwards instead.
        final List<BigDecimal> chargeProjected = zeroAmounts(installments.size());
        if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
            final List<BigDecimal> erProjected = loanDeferredChargeEffectiveRateService.projectedAmounts(loan, balance, installments);
            for (int i = 0; i < installments.size(); i++) {
                chargeProjected.set(i, i < erProjected.size() ? erProjected.get(i) : BigDecimal.ZERO);
            }
            // Stored solves already use the unrecognized amount after a waive or charge adjustment. Cap the stitched
            // plan to the remaining deferred amount instead of subtracting the adjustment a second time.
            capProjectedToNetDeferred(chargeProjected, netDeferred(balance));
            addToTotals(installments.size(), chargeProjected, chargeActual, projected, actual);
            return;
        }
        final LocalDate maturityDate = resolvePlanMaturityDate(loan, installments);
        final LocalDate windowEnd = LoanDeferredChargeAmortizationProcessingServiceImpl.resolveWindowEnd(balance, maturityDate);
        final BigDecimal alreadyRecognized = LoanDeferredChargeFlatRecognition.recognizedFromMappings(mappings);
        final WindowState window = LoanDeferredChargeFlatRecognition.planWindow(balance, windowEnd, mappings, alreadyRecognized);
        final LocalDate balanceDate = balance.getDate();
        final boolean invertedWindow = balanceDate != null && windowEnd != null && balanceDate.isAfter(windowEnd);
        final int invertedPlanIndex = invertedWindow ? installmentIndexForDate(installments, balanceDate) : -1;
        final BigDecimal invertedPlanAmount = invertedWindow ? recognizable(balance, window, windowEnd, loan) : BigDecimal.ZERO;
        for (int i = 0; i < installments.size(); i++) {
            final LoanRepaymentScheduleInstallment installment = installments.get(i);
            final BigDecimal periodProjected = invertedWindow ? (i == invertedPlanIndex ? invertedPlanAmount : BigDecimal.ZERO)
                    : projectedAmount(balance, window, installment.getFromDate(), installment.getDueDate(), loan);
            chargeProjected.set(i, periodProjected);
        }
        reduceFromLastPeriod(chargeProjected, MathUtil.nullToZero(balance.getAmountAdjustment()));
        addToTotals(installments.size(), chargeProjected, chargeActual, projected, actual);
    }

    private static void addToTotals(final int size, final List<BigDecimal> chargeProjected, final List<BigDecimal> chargeActual,
            final List<BigDecimal> projected, final List<BigDecimal> actual) {
        for (int i = 0; i < size; i++) {
            projected.set(i, projected.get(i).add(chargeProjected.get(i)));
            actual.set(i, actual.get(i).add(chargeActual.get(i)));
        }
    }

    private static List<BigDecimal> zeroAmounts(final int size) {
        final List<BigDecimal> amounts = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            amounts.add(BigDecimal.ZERO);
        }
        return amounts;
    }

    private static BigDecimal netDeferred(final LoanDeferredChargeBalance balance) {
        return MathUtil.subtract(MathUtil.nullToZero(balance.getAmount()), MathUtil.nullToZero(balance.getAmountAdjustment()));
    }

    private static void capProjectedToNetDeferred(final List<BigDecimal> amounts, final BigDecimal netDeferred) {
        BigDecimal total = BigDecimal.ZERO;
        for (final BigDecimal amount : amounts) {
            total = total.add(MathUtil.nullToZero(amount));
        }
        if (total.compareTo(netDeferred) > 0) {
            reduceFromLastPeriod(amounts, total.subtract(netDeferred));
        }
    }

    private static void reduceFromLastPeriod(final List<BigDecimal> amounts, final BigDecimal reduction) {
        BigDecimal remaining = reduction;
        for (int i = amounts.size() - 1; i >= 0 && MathUtil.isGreaterThanZero(remaining); i--) {
            final BigDecimal available = amounts.get(i);
            if (!MathUtil.isGreaterThanZero(available)) {
                continue;
            }
            final BigDecimal taken = available.min(remaining);
            amounts.set(i, available.subtract(taken));
            remaining = remaining.subtract(taken);
        }
    }

    private BigDecimal projectedAmount(final LoanDeferredChargeBalance balance, final WindowState window, final LocalDate fromDate,
            final LocalDate dueDate, final Loan loan) {
        if (fromDate == null || dueDate == null || !fromDate.isBefore(dueDate)) {
            return BigDecimal.ZERO;
        }
        final BigDecimal atEnd = recognizable(balance, window, dueDate, loan);
        final BigDecimal atStart = recognizable(balance, window, fromDate, loan);
        return atEnd.subtract(atStart);
    }

    private BigDecimal recognizable(final LoanDeferredChargeBalance balance, final WindowState window, final LocalDate exclusiveEnd,
            final Loan loan) {
        return LoanDeferredChargeFlatRecognition.planRecognizable(balance, List.of(), window, exclusiveEnd,
                Objects.requireNonNull(loan.getCurrency()));
    }

    private static int installmentIndexForDate(final List<LoanRepaymentScheduleInstallment> installments, final LocalDate date) {
        if (date == null || installments.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < installments.size(); i++) {
            final LoanRepaymentScheduleInstallment installment = installments.get(i);
            if (installment.getFromDate() != null && installment.getDueDate() != null && !date.isBefore(installment.getFromDate())
                    && date.isBefore(installment.getDueDate())) {
                return i;
            }
        }
        // Mapping dates on or after the last due date belong to the last installment so booked income is not dropped.
        final LoanRepaymentScheduleInstallment last = installments.getLast();
        if (last.getDueDate() != null && !date.isBefore(last.getDueDate())) {
            return installments.size() - 1;
        }
        return 0;
    }

    /** Plan window follows expected maturity, which stays on the current installment end after close or overpay. */
    private static LocalDate resolvePlanMaturityDate(final Loan loan, final List<LoanRepaymentScheduleInstallment> installments) {
        final LocalDate expectedMaturityDate = loan.getExpectedMaturityDate();
        if (expectedMaturityDate != null) {
            return expectedMaturityDate;
        }
        if (!installments.isEmpty()) {
            final LocalDate lastDueDate = installments.getLast().getDueDate();
            if (lastDueDate != null) {
                return lastDueDate;
            }
        }
        return DateUtils.getBusinessLocalDate();
    }
}
