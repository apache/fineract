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
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.charge.domain.ChargeAmortizationCalculationType;
import org.apache.fineract.portfolio.charge.exception.LoanChargeNotFoundException;
import org.apache.fineract.portfolio.loanaccount.data.AmortizationAllocationMappingDTO;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeAmortizationPeriod;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeCombinedAmortizationSchedule;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeDetails;
import org.apache.fineract.portfolio.loanaccount.data.LoanDeferredChargeSummaryTotals;
import org.apache.fineract.portfolio.loanaccount.domain.AmortizationType;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanAmortizationAllocationMappingRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanCharge;
import org.apache.fineract.portfolio.loanaccount.domain.LoanChargeRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanDeferredChargeBalance;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransaction;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.repository.LoanDeferredChargeBalanceRepository;
import org.apache.fineract.portfolio.loanaccount.util.EqualAmortizationUtil;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
public class LoanDeferredChargeReadPlatformServiceImpl implements LoanDeferredChargeReadPlatformService {

    private final LoanRepositoryWrapper loanRepository;
    private final LoanDeferredChargeBalanceRepository loanDeferredChargeBalanceRepository;
    private final LoanChargeRepository loanChargeRepository;
    private final LoanTransactionRepository loanTransactionRepository;
    private final LoanAmortizationAllocationMappingRepository loanAmortizationAllocationMappingRepository;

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
        final LoanCharge loanCharge = loanChargeRepository.findById(loanChargeId)
                .orElseThrow(() -> new LoanChargeNotFoundException(loanChargeId));
        if (loanCharge.getLoan() == null || loanCharge.hasNotLoanIdentifiedBy(loanId)) {
            throw new LoanChargeNotFoundException(loanChargeId, loanId);
        }
        final LoanDeferredChargeBalance balance = loanDeferredChargeBalanceRepository
                .findByLoanIdAndLoanChargeIdAndDeletedFalseAndClosedFalse(loanId, loanChargeId)
                .orElseThrow(() -> new LoanChargeNotFoundException(loanChargeId, loanId));
        rejectEffectiveRateSchedule(balance);
        return new LoanDeferredChargeAmortizationSchedule(loanChargeId, buildPeriods(loan, List.of(balance)));
    }

    @Override
    @Transactional(readOnly = true)
    public LoanDeferredChargeCombinedAmortizationSchedule retrieveCombinedAmortizationSchedule(final Long loanId) {
        final Loan loan = requireLoanWithChargeAmortization(loanId);
        final List<LoanDeferredChargeBalance> balances = loanDeferredChargeBalanceRepository
                .findAllByLoanIdAndDeletedFalseAndClosedFalse(loanId);
        balances.forEach(this::rejectEffectiveRateSchedule);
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

    private void rejectEffectiveRateSchedule(final LoanDeferredChargeBalance balance) {
        if (balance.getCalculationType() == ChargeAmortizationCalculationType.EFFECTIVE_RATE) {
            throw new GeneralPlatformDomainRuleException("error.msg.loan.deferred.charge.schedule.effective.rate.not.supported",
                    "Deferred charge amortization schedule is not supported for EFFECTIVE_RATE calculation",
                    Objects.requireNonNull(balance.getLoanCharge()).getId());
        }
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
        final List<AmortizationAllocationMappingDTO> mappings = deferredCharge == null ? List.of()
                : loanAmortizationAllocationMappingRepository.findNonReversedAmortizationMappingsByBaseTransactionAndLoan(
                        Objects.requireNonNull(deferredCharge.getId()), loanId);
        for (final AmortizationAllocationMappingDTO mapping : mappings) {
            final int index = installmentIndexForDate(installments, mapping.getAmortizationDate());
            if (index < 0) {
                continue;
            }
            final BigDecimal signed = mapping.getAmortizationType() == AmortizationType.AM_ADJ
                    ? MathUtil.nullToZero(mapping.getAmount()).negate()
                    : MathUtil.nullToZero(mapping.getAmount());
            actual.set(index, actual.get(index).add(signed));
        }

        // Plan uses the contractual window and the current installment rows.
        final LocalDate maturityDate = resolvePlanMaturityDate(loan, installments);
        final LocalDate windowEnd = LoanDeferredChargeAmortizationProcessingServiceImpl.resolveWindowEnd(balance, maturityDate);
        final List<EqualAmortizationUtil.AmortizationAdjustment> adjustments = deferredCharge == null ? List.of()
                : LoanDeferredChargeAmortizationProcessingServiceImpl.adjustmentsForBalance(balance,
                        loanTransactionRepository.findAdjustments(deferredCharge));
        final LocalDate balanceDate = balance.getDate();
        final boolean invertedWindow = balanceDate != null && windowEnd != null && balanceDate.isAfter(windowEnd);
        final int invertedPlanIndex = invertedWindow ? installmentIndexForDate(installments, balanceDate) : -1;
        final BigDecimal invertedPlanAmount = invertedWindow ? recognizable(balance, adjustments, windowEnd, windowEnd, loan)
                : BigDecimal.ZERO;
        for (int i = 0; i < installments.size(); i++) {
            final LoanRepaymentScheduleInstallment installment = installments.get(i);
            final BigDecimal periodProjected = invertedWindow ? (i == invertedPlanIndex ? invertedPlanAmount : BigDecimal.ZERO)
                    : projectedAmount(balance, adjustments, windowEnd, installment.getFromDate(), installment.getDueDate(), loan);
            projected.set(i, projected.get(i).add(periodProjected));
        }
    }

    private BigDecimal projectedAmount(final LoanDeferredChargeBalance balance,
            final List<EqualAmortizationUtil.AmortizationAdjustment> adjustments, final LocalDate windowEnd, final LocalDate fromDate,
            final LocalDate dueDate, final Loan loan) {
        if (fromDate == null || dueDate == null || !fromDate.isBefore(dueDate)) {
            return BigDecimal.ZERO;
        }
        final BigDecimal atEnd = recognizable(balance, adjustments, windowEnd, dueDate, loan);
        final BigDecimal atStart = recognizable(balance, adjustments, windowEnd, fromDate, loan);
        return atEnd.subtract(atStart);
    }

    private BigDecimal recognizable(final LoanDeferredChargeBalance balance,
            final List<EqualAmortizationUtil.AmortizationAdjustment> adjustments, final LocalDate windowEnd, final LocalDate exclusiveEnd,
            final Loan loan) {
        final LocalDate balanceDate = Objects.requireNonNull(balance.getDate());
        final BigDecimal amount = Objects.requireNonNull(balance.getAmount());
        final LocalDate resolvedWindowEnd = Objects.requireNonNull(windowEnd);
        final LocalDate resolvedExclusiveEnd = Objects.requireNonNull(exclusiveEnd);
        final MonetaryCurrency currency = Objects.requireNonNull(loan.getCurrency());
        // A window with length recognizes nothing before the balance date. A zero-length window recognizes on that
        // date.
        if (balanceDate.isBefore(resolvedWindowEnd) && !resolvedExclusiveEnd.isAfter(balanceDate)) {
            return BigDecimal.ZERO;
        }
        final boolean invertedWindow = balanceDate.isAfter(resolvedWindowEnd);
        final boolean windowReached = !resolvedExclusiveEnd.isBefore(resolvedWindowEnd);
        // Before the window end, omit later adjustments: the util walks every segment before it stops at tillDate.
        // Once the exclusive end reaches the window end, include every adjustment so a date after the window is
        // clamped.
        final List<EqualAmortizationUtil.AmortizationAdjustment> adjustmentsTillExclusiveEnd = invertedWindow || windowReached ? adjustments
                : adjustments.stream().filter(adjustment -> adjustment.date() == null || adjustment.date().isBefore(resolvedExclusiveEnd))
                        .toList();
        return EqualAmortizationUtil.calculateTotalAmortizationTillDate(amount, balanceDate, adjustmentsTillExclusiveEnd, resolvedWindowEnd,
                resolvedExclusiveEnd, currency).getAmount();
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
