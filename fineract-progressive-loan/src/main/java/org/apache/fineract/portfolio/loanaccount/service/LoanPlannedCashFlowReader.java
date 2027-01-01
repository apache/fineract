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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.MathUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.loanaccount.mapper.LoanConfigurationDetailsMapper;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculator;
import org.apache.fineract.portfolio.loanproduct.calc.EMICalculatorDataMapper;
import org.apache.fineract.portfolio.loanproduct.calc.data.PlannedRepaymentPeriodData;
import org.apache.fineract.portfolio.loanproduct.calc.data.ProgressiveLoanInterestScheduleModel;
import org.apache.fineract.portfolio.loanproduct.calc.data.RepaymentPeriod;

@RequiredArgsConstructor
public class LoanPlannedCashFlowReader {

    private final InterestScheduleModelRepositoryWrapper interestScheduleModelRepository;
    private final EMICalculator emiCalculator;
    private final LoanMeetingCalendarService loanMeetingCalendarService;
    private final LoanTransactionRepository loanTransactionRepository;

    public List<PlannedRepaymentPeriodData> retrievePlannedPeriods(final Loan loan, final LocalDate fromDate) {
        final Optional<ProgressiveLoanInterestScheduleModel> model = isScheduleChangedOutsideModel(loan) ? Optional.empty()
                : interestScheduleModelRepository.extractModel(interestScheduleModelRepository.findOneByLoan(loan));
        final List<PlannedRepaymentPeriodData> periods = model.isPresent() ? emiCalculator.getPlannedRepaymentPeriods(model.get(), fromDate)
                : installmentPeriods(loan, fromDate);
        return withoutLaterPayments(loan, fromDate, periods);
    }

    /**
     * Without interest recalculation, a re-age or a re-amortization changes only the installments. The saved model
     * keeps the earlier schedule. The new transaction is not always in the transactions of the loan, thus the check
     * reads the database.
     */
    private boolean isScheduleChangedOutsideModel(final Loan loan) {
        return !loan.isInterestBearingAndInterestRecalculationEnabled()
                && loanTransactionRepository.existsNonReversedByLoanAndTypesAndOnOrAfterDate(loan,
                        Set.of(LoanTransactionType.REAGE, LoanTransactionType.REAMORTIZE), loan.getDisbursementDate());
    }

    /**
     * Only an amount paid until {@code fromDate} is prepaid on that date. For a date in the past, the later payments
     * belong to the planned cash flows.
     */
    private static List<PlannedRepaymentPeriodData> withoutLaterPayments(final Loan loan, final LocalDate fromDate,
            final List<PlannedRepaymentPeriodData> periods) {
        if (!DateUtils.isBeforeBusinessDate(fromDate)) {
            return periods;
        }
        final Map<LocalDate, BigDecimal> paidLater = new HashMap<>();
        loan.getLoanTransactions().stream()
                .filter(transaction -> transaction.isNotReversed() && transaction.isRepaymentLikeType()
                        && DateUtils.isAfter(transaction.getTransactionDate(), fromDate))
                .flatMap(transaction -> transaction.getLoanTransactionToRepaymentScheduleMappings().stream())
                .filter(mapping -> !mapping.getLoanRepaymentScheduleInstallment().isDownPayment())
                .forEach(mapping -> paidLater.merge(mapping.getLoanRepaymentScheduleInstallment().getDueDate(),
                        MathUtil.nullToZero(mapping.getPrincipalPortion()).add(MathUtil.nullToZero(mapping.getInterestPortion())),
                        BigDecimal::add));
        return periods.stream()
                .map(period -> new PlannedRepaymentPeriodData(period.fromDate(), period.dueDate(), period.yearFraction(),
                        period.plannedAmount(),
                        MathUtil.negativeToZero(period.prepaidAmount().subtract(paidLater.getOrDefault(period.dueDate(), BigDecimal.ZERO))),
                        period.interestEarned()))
                .toList();
    }

    public boolean hasSavedModel(final Loan loan) {
        return loan != null && loan.getId() != null && interestScheduleModelRepository.findOneByLoanId(loan.getId()).isPresent();
    }

    private List<PlannedRepaymentPeriodData> installmentPeriods(final Loan loan, final LocalDate fromDate) {
        final MathContext mc = MoneyHelper.getMathContext();
        final MonetaryCurrency currency = loan.getCurrency();
        final List<LoanRepaymentScheduleInstallment> installments = loan.getRepaymentScheduleInstallments().stream()
                .filter(installment -> !installment.isDownPayment() && !installment.isAdditional()
                        && DateUtils.isBefore(installment.getFromDate(), installment.getDueDate()))
                .toList();
        if (installments.isEmpty()) {
            return List.of();
        }
        final ProgressiveLoanInterestScheduleModel periodModel = emiCalculator.generateInstallmentInterestScheduleModel(
                EMICalculatorDataMapper.toRepaymentScheduleInstallmentDataList(installments),
                LoanConfigurationDetailsMapper.map(loan, loanMeetingCalendarService),
                loan.getLoanProductRelatedDetail().getInstallmentAmountInMultiplesOf(), mc);
        final List<LoanRepaymentScheduleInstallment> remaining = installments.stream()
                .filter(installment -> DateUtils.isAfter(installment.getDueDate(), fromDate)).toList();

        final List<PlannedRepaymentPeriodData> periods = new ArrayList<>(remaining.size());
        for (final LoanRepaymentScheduleInstallment installment : remaining) {
            final LocalDate start = DateUtils.isAfter(fromDate, installment.getFromDate()) ? fromDate : installment.getFromDate();
            final RepaymentPeriod repaymentPeriod = periodModel
                    .findRepaymentPeriodByFromAndDueDate(installment.getFromDate(), installment.getDueDate()).orElseThrow();
            final BigDecimal paid = installment.getPrincipalCompleted(currency).plus(installment.getInterestPaid(currency)).getAmount();
            periods.add(new PlannedRepaymentPeriodData(start, installment.getDueDate(),
                    emiCalculator.calculateYearFraction(periodModel, repaymentPeriod, start, installment.getDueDate()),
                    plannedAmount(installment, currency), paid, interestByDay(installment, start, currency, mc)));
        }
        return periods;
    }

    private static BigDecimal plannedAmount(final LoanRepaymentScheduleInstallment installment, final MonetaryCurrency currency) {
        return installment.getPrincipal(currency).plus(installment.getInterestCharged(currency)).getAmount();
    }

    private static BigDecimal interestByDay(final LoanRepaymentScheduleInstallment installment, final LocalDate start,
            final MonetaryCurrency currency, final MathContext mc) {
        final BigDecimal days = BigDecimal.valueOf(DateUtils.getDifferenceInDays(installment.getFromDate(), installment.getDueDate()));
        final BigDecimal remainingDays = BigDecimal.valueOf(DateUtils.getDifferenceInDays(start, installment.getDueDate()));
        if (days.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return installment.getInterestCharged(currency).getAmount().multiply(remainingDays, mc).divide(days, mc);
    }
}
