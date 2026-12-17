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
package org.apache.fineract.portfolio.workingcapitalloan.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentPeriodAndRuleRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDelinquencyRangeSchedule;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanDelinquencyRangeScheduleMapper;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanDelinquencyActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanDelinquencyRangeScheduleRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanDelinquencyRangeScheduleTagHistoryRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * The effect of a chargeback on the delinquency range schedule: 30-day periods from 1 January 2026 with a minimum
 * payment of 1,000. The repository queries run against the list of periods.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanDelinquencyChargebackTest {

    private static final Long LOAN_ID = 1L;
    private static final BigDecimal BASE = new BigDecimal("1000");
    private static final LocalDate START = LocalDate.of(2026, 1, 1);

    @Mock
    private WorkingCapitalLoanDelinquencyRangeScheduleRepository rangeScheduleRepository;
    @Mock
    private WorkingCapitalLoanDelinquencyRangeScheduleTagHistoryRepository tagHistoryRepository;
    @Mock
    private WorkingCapitalLoanDelinquencyActionRepository actionRepository;
    @Mock
    private WorkingCapitalLoanDelinquencyRangeScheduleMapper mapper;
    @Mock
    private DelinquencyMinimumPaymentPeriodAndRuleRepository minimumPaymentPeriodAndRuleRepository;
    @Mock
    private WorkingCapitalLoanDelinquencyClassificationService classificationService;
    @Mock
    private WorkingCapitalLoanTransactionRepository transactionRepository;

    @InjectMocks
    private WorkingCapitalLoanDelinquencyRangeScheduleServiceImpl underTest;

    private final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = new ArrayList<>();
    private final WorkingCapitalLoanProductRelatedDetails details = new WorkingCapitalLoanProductRelatedDetails();
    private final WorkingCapitalLoanBalance balance = mock(WorkingCapitalLoanBalance.class);
    private final WorkingCapitalLoan loan = new WorkingCapitalLoan();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        loan.setId(LOAN_ID);
        loan.setLoanProductRelatedDetails(details);
        loan.setBalance(balance);
        principalOutstanding("8050");
        businessDate(START.plusDays(20));

        when(rangeScheduleRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(rangeScheduleRepository.findByLoanIdOrderByPeriodNumberAsc(LOAN_ID)).thenAnswer(invocation -> List.copyOf(periods));
        when(rangeScheduleRepository.findPastOpenPeriodsForRepayment(eq(LOAN_ID), any())).thenAnswer(invocation -> {
            final LocalDate date = invocation.getArgument(1);
            return periods.stream().filter(period -> period.getToDate().isBefore(date) && isOpen(period) && !period.getReset()).toList();
        });
        when(rangeScheduleRepository.findByLoanIdAndFromDateLessThanEqualAndToDateGreaterThanEqual(eq(LOAN_ID), any(), any()))
                .thenAnswer(invocation -> {
                    final LocalDate date = invocation.getArgument(1);
                    return periods.stream().filter(period -> !period.getFromDate().isAfter(date) && !period.getToDate().isBefore(date))
                            .findFirst();
                });
        when(rangeScheduleRepository.findOpenPeriodsExceedingRemainingBalanceCap(eq(LOAN_ID), any())).thenAnswer(invocation -> {
            final BigDecimal outstanding = invocation.getArgument(1);
            return periods.stream()
                    .filter(period -> isOpen(period) && period.getExpectedAmount().compareTo(period.getPaidAmount().add(outstanding)) > 0)
                    .toList();
        });
        when(rangeScheduleRepository.findByLoanIdAndToDateLessThanEqualAndMinPaymentCriteriaMetIsNull(eq(LOAN_ID), any()))
                .thenAnswer(invocation -> {
                    final LocalDate date = invocation.getArgument(1);
                    return periods.stream().filter(period -> !period.getToDate().isAfter(date) && period.getMinPaymentCriteriaMet() == null)
                            .toList();
                });
        addPeriod(1);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void chargebackRaisesTheMinimumPaymentOfItsPeriod() {
        repayments(payment(5, "1000"));
        chargebacks(chargeback(20, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1050", "1000", "50", null);
        assertThat(period(1).getChargebackAmount()).isEqualByComparingTo("50");
        assertThat(period(1).getBaseExpectedAmount()).isEqualByComparingTo(BASE);
    }

    @Test
    void periodIsNotMetAfterItsEndWhenTheChargedBackAmountIsNotPaid() {
        addPeriod(2);
        businessDate(START.plusDays(35));
        repayments(payment(5, "1000"));
        chargebacks(chargeback(20, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1050", "1000", "50", false);
        assertPeriod(2, "1000", "0", "1000", null);
    }

    @Test
    void periodIsMetWhenTheChargedBackAmountIsPaidAgain() {
        repayments(payment(5, "1000"), payment(22, "50"));
        chargebacks(chargeback(20, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1050", "1050", "0", true);
    }

    @Test
    void chargebackInTheSecondPeriodDoesNotChangeTheFirstPeriod() {
        addPeriod(2);
        businessDate(START.plusDays(40));
        repayments(payment(5, "1000"));
        chargebacks(chargeback(40, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1000", "1000", "0", true);
        assertPeriod(2, "1050", "0", "1050", null);
    }

    @Test
    void settingOffLeavesTheMinimumPayment() {
        details.setChargebackRaisesDelinquencyMinimumPayment(false);
        repayments(payment(5, "1000"));
        chargebacks(chargeback(20, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1000", "1000", "0", true);
        assertThat(period(1).getChargebackAmount()).isEqualByComparingTo("0");
    }

    @Test
    void breachSettingDoesNotAffectDelinquency() {
        details.setChargebackRaisesBreachMinimumPayment(false);
        repayments(payment(5, "1000"));
        chargebacks(chargeback(20, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1050", "1000", "50", null);
    }

    @Test
    void twoChargebacksInOnePeriodAddUp() {
        repayments(payment(5, "1000"));
        chargebacks(chargeback(19, "50"), chargeback(20, "25"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1075", "1000", "75", null);
    }

    @Test
    void undoAndReplayKeepTheFiguresRight() {
        repayments(payment(5, "1000"));
        chargebacks(chargeback(20, "50"));
        underTest.reprocessSchedulePeriods(loan);
        underTest.reprocessSchedulePeriods(loan);
        assertPeriod(1, "1050", "1000", "50", null);

        chargebacks();
        principalOutstanding("8000");
        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1000", "1000", "0", true);
        assertThat(period(1).getChargebackAmount()).isEqualByComparingTo("0");
    }

    @Test
    void replayOfAPeriodWithoutBaseAmountDoesNotAddTheChargebackTwice() {
        period(1).setBaseExpectedAmount(null);
        repayments(payment(5, "1000"));
        chargebacks(chargeback(20, "50"));

        underTest.reprocessSchedulePeriods(loan);
        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1050", "1000", "50", null);
    }

    /** A backdated repayment made an overpayment of 20 before the chargeback, and it pays 20 of the chargeback back. */
    @Test
    void overpaymentBeforeTheChargebackCountsOnce() {
        businessDate(START.plusDays(20));
        principalOutstanding("30");
        repayments(payment(5, "1020"));
        chargebacks(chargeback(20, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1050", "1020", "30", null);
    }

    @Test
    void earlierDelinquentPeriodOfAnActiveLoanStaysDelinquent() {
        addPeriod(2);
        businessDate(START.plusDays(40));
        repayments(payment(5, "400"));
        chargebacks(chargeback(40, "50"));

        underTest.reprocessSchedulePeriods(loan);

        assertPeriod(1, "1000", "400", "600", false);
        assertPeriod(2, "1050", "0", "1050", null);
    }

    private void addPeriod(final int number) {
        final WorkingCapitalLoanDelinquencyRangeSchedule period = new WorkingCapitalLoanDelinquencyRangeSchedule();
        period.setLoan(loan);
        period.setPeriodNumber(number);
        period.setFromDate(START.plusDays(30L * (number - 1)));
        period.setToDate(START.plusDays(30L * number - 1));
        period.setBaseExpectedAmount(BASE);
        period.setExpectedAmount(BASE);
        period.setPaidAmount(BigDecimal.ZERO);
        period.setOutstandingAmount(BASE);
        periods.add(period);
    }

    private WorkingCapitalLoanDelinquencyRangeSchedule period(final int number) {
        return periods.get(number - 1);
    }

    private static boolean isOpen(final WorkingCapitalLoanDelinquencyRangeSchedule period) {
        return !Boolean.TRUE.equals(period.getMinPaymentCriteriaMet());
    }

    private void principalOutstanding(final String amount) {
        when(balance.getPrincipalOutstanding()).thenReturn(new BigDecimal(amount));
    }

    private void businessDate(final LocalDate date) {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, date)));
    }

    private void repayments(final TransactionDateAndAmountHolder... repayments) {
        when(transactionRepository.fetchTransactionDateAndAmount(LOAN_ID, LoanTransactionType.getRepaymentLikeTransactionTypes()))
                .thenReturn(List.of(repayments));
    }

    private void chargebacks(final TransactionDateAndAmountHolder... chargebacks) {
        when(transactionRepository.findActiveChargebackAmounts(LOAN_ID)).thenReturn(List.of(chargebacks));
    }

    private static TransactionDateAndAmountHolder payment(final int day, final String amount) {
        return new TransactionDateAndAmountHolder(START.plusDays(day), new BigDecimal(amount));
    }

    private static TransactionDateAndAmountHolder chargeback(final int day, final String amount) {
        return new TransactionDateAndAmountHolder(START.plusDays(day), new BigDecimal(amount));
    }

    private void assertPeriod(final int number, final String expected, final String paid, final String outstanding, final Boolean met) {
        final WorkingCapitalLoanDelinquencyRangeSchedule period = period(number);
        assertThat(period.getExpectedAmount()).as("expected amount of period " + number).isEqualByComparingTo(expected);
        assertThat(period.getPaidAmount()).as("paid amount of period " + number).isEqualByComparingTo(paid);
        assertThat(period.getOutstandingAmount()).as("outstanding amount of period " + number).isEqualByComparingTo(outstanding);
        assertThat(Optional.ofNullable(period.getMinPaymentCriteriaMet())).as("criteria met of period " + number)
                .isEqualTo(Optional.ofNullable(met));
    }
}
