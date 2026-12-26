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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyAction;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyBucket;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyFrequencyType;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentPeriodAndRule;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentPeriodAndRuleRepository;
import org.apache.fineract.portfolio.delinquency.domain.DelinquencyMinimumPaymentType;
import org.apache.fineract.portfolio.workingcapitalloan.calc.ProjectedAmortizationScheduleModel.ChargebackAfterMaturity;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanDelinquencyAction;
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
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * The delinquency range periods after a chargeback that is dated after the maturity date: 30-day periods from 1 January
 * 2026 with a minimum payment of 1,000. The loan is paid off in period 1. The repository queries run against the list
 * of periods.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanDelinquencyChargebackAfterMaturityTest {

    private static final Long LOAN_ID = 1L;
    private static final Long BUCKET_ID = 2L;
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate PERIOD_1_END = LocalDate.of(2026, 1, 30);
    private static final LocalDate PAYOFF = LocalDate.of(2026, 1, 11);
    private static final LocalDate AFTER_THE_PERIOD = LocalDate.of(2026, 3, 1);
    private static final LocalDate IN_THE_PERIOD = LocalDate.of(2026, 1, 21);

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
    @Mock
    private WorkingCapitalLoanChargebackAfterMaturityResolver chargebackAfterMaturityResolver;

    @InjectMocks
    private WorkingCapitalLoanDelinquencyRangeScheduleServiceImpl underTest;

    private final List<WorkingCapitalLoanDelinquencyRangeSchedule> periods = new ArrayList<>();
    private final WorkingCapitalLoanBalance balance = mock(WorkingCapitalLoanBalance.class);
    private final WorkingCapitalLoan loan = mock(WorkingCapitalLoan.class);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        final DelinquencyBucket bucket = mock(DelinquencyBucket.class);
        when(bucket.getId()).thenReturn(BUCKET_ID);
        final WorkingCapitalLoanProductRelatedDetails details = new WorkingCapitalLoanProductRelatedDetails();
        details.setDelinquencyBucket(bucket);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.getLoanProductRelatedDetails()).thenReturn(details);
        when(loan.getBalance()).thenReturn(balance);
        when(loan.getApprovedPrincipal()).thenReturn(new BigDecimal("5000"));
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("EUR", 2, null));
        final DelinquencyMinimumPaymentPeriodAndRule rule = mock(DelinquencyMinimumPaymentPeriodAndRule.class);
        when(rule.getFrequency()).thenReturn(30);
        when(rule.getFrequencyType()).thenReturn(DelinquencyFrequencyType.DAYS);
        when(rule.getMinimumPayment()).thenReturn(new BigDecimal("1000"));
        when(rule.getMinimumPaymentType()).thenReturn(DelinquencyMinimumPaymentType.FLAT);
        when(minimumPaymentPeriodAndRuleRepository.findByBucketId(BUCKET_ID)).thenReturn(Optional.of(rule));

        when(rangeScheduleRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            final WorkingCapitalLoanDelinquencyRangeSchedule period = invocation.getArgument(0);
            if (!periods.contains(period)) {
                periods.add(period);
            }
            return period;
        });
        doAnswer(invocation -> {
            final Iterable<WorkingCapitalLoanDelinquencyRangeSchedule> deleted = invocation.getArgument(0);
            deleted.forEach(periods::remove);
            return null;
        }).when(rangeScheduleRepository).deleteAll(any());
        when(rangeScheduleRepository.findByLoanIdOrderByPeriodNumberAsc(LOAN_ID)).thenAnswer(invocation -> List.copyOf(periods));
        when(rangeScheduleRepository.findTopByLoanIdOrderByPeriodNumberDesc(LOAN_ID)).thenAnswer(
                invocation -> periods.stream().max(Comparator.comparing(WorkingCapitalLoanDelinquencyRangeSchedule::getPeriodNumber)));
        when(rangeScheduleRepository.existsByLoanIdAndPreviousToDateBeforeChargebackIsNotNull(LOAN_ID))
                .thenAnswer(invocation -> periods.stream().anyMatch(WorkingCapitalLoanDelinquencyRangeSchedule::isStartedByChargeback));
        when(rangeScheduleRepository.findCurrentOpenPeriod(eq(LOAN_ID), any())).thenAnswer(invocation -> {
            final LocalDate date = invocation.getArgument(1);
            return periods.stream().filter(period -> !period.getFromDate().isAfter(date) && !period.getToDate().isBefore(date)).findFirst();
        });
        addPeriod(1, START, PERIOD_1_END);
        outstanding("400");
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void chargebackAfterTheLastPeriodStartsAPeriodOnItsDateAndLeavesTheGap() {
        startOn(AFTER_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-30");
        assertThat(periods.getLast().isStartedByChargeback()).isTrue();
        assertThat(periods.getLast().getPreviousToDateBeforeChargeback()).isEqualTo(PERIOD_1_END);
        assertThat(periods.getLast().getBaseExpectedAmount()).isEqualByComparingTo("1000");
    }

    @Test
    void chargebackInTheLastPeriodCutsThatPeriod() {
        startOn(IN_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-20", "2: 2026-01-21 - 2026-02-19");
        assertThat(periods.getLast().getPreviousToDateBeforeChargeback()).isEqualTo(PERIOD_1_END);
    }

    @Test
    void periodsGeneratedAfterTheChargebackDateAreReplacedAndTheirTagsGoFirst() {
        addPeriod(2, LocalDate.of(2026, 1, 31), LocalDate.of(2026, 3, 1));

        startOn(IN_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-20", "2: 2026-01-21 - 2026-02-19");
        final InOrder order = inOrder(tagHistoryRepository, rangeScheduleRepository);
        order.verify(tagHistoryRepository).findByRangeScheduleIn(any());
        order.verify(tagHistoryRepository).flush();
        order.verify(rangeScheduleRepository).deleteAll(any());
        order.verify(rangeScheduleRepository).flush();
    }

    @Test
    void aPeriodThatStartsOnTheChargebackDateStays() {
        startOn(PERIOD_1_END.plusDays(1));
        startOn(PERIOD_1_END.plusDays(1));

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01");
    }

    @Test
    void periodsReachThePayoffBeforeTheNewPeriodStarts() {
        businessDate(AFTER_THE_PERIOD.plusMonths(2));
        chargebacksAfterMaturity(new ChargebackAfterMaturity(AFTER_THE_PERIOD.plusMonths(2), LocalDate.of(2026, 2, 10)));

        underTest.startPeriodsAtChargebacksAfterMaturity(loan, AFTER_THE_PERIOD.plusMonths(2));

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-05-01 - 2026-05-30");
    }

    @Test
    void anEarlierChargebackAfterMaturityDoesNotStartAPeriodAgain() {
        businessDate(AFTER_THE_PERIOD);
        chargebacksAfterMaturity(new ChargebackAfterMaturity(IN_THE_PERIOD, PAYOFF));

        underTest.startPeriodsAtChargebacksAfterMaturity(loan, AFTER_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-30");
    }

    @Test
    void theNewPeriodUsesTheLatestReschedule() {
        final WorkingCapitalLoanDelinquencyAction reschedule = action(DelinquencyAction.RESCHEDULE, START.plusDays(3), null);
        reschedule.setFrequency(10);
        reschedule.setFrequencyType(DelinquencyFrequencyType.DAYS);
        reschedule.setMinimumPayment(new BigDecimal("250"));
        reschedule.setMinimumPaymentType(DelinquencyMinimumPaymentType.FLAT);
        when(actionRepository.findByWorkingCapitalLoanIdAndActionOrderByIdDesc(LOAN_ID, DelinquencyAction.RESCHEDULE))
                .thenReturn(List.of(reschedule));

        startOn(AFTER_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-10");
        assertThat(periods.getLast().getBaseExpectedAmount()).isEqualByComparingTo("250");
    }

    @Test
    void aPauseThatContainsTheChargebackDateCountsFromThatDate() {
        actions(action(DelinquencyAction.PAUSE, AFTER_THE_PERIOD.minusDays(5), AFTER_THE_PERIOD.plusDays(4)));

        startOn(AFTER_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-04-04");
    }

    @Test
    void aLaterPauseDoesNotMoveTheChargebackPeriodOrThePeriodsBeforeIt() {
        startOn(AFTER_THE_PERIOD);

        underTest.extendPeriodsForPause(loan, START.plusDays(5), AFTER_THE_PERIOD.plusDays(4));

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-04-04");
    }

    @Test
    void aRescheduleKeepsTheStartDateOfTheChargebackPeriod() {
        startOn(AFTER_THE_PERIOD);
        final WorkingCapitalLoanDelinquencyAction reschedule = action(DelinquencyAction.RESCHEDULE, AFTER_THE_PERIOD, null);
        reschedule.setFrequency(20);
        reschedule.setFrequencyType(DelinquencyFrequencyType.DAYS);

        underTest.rescheduleMinimumPayment(loan, reschedule);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-20");
    }

    @Test
    void undoOnAPaidOffLoanRestoresTheScheduleAndGeneratesNothing() {
        startOn(IN_THE_PERIOD);
        chargebacksAfterMaturity();
        outstanding("0");
        businessDate(AFTER_THE_PERIOD);

        underTest.reprocessSchedulePeriods(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30");
    }

    /** The undo of the payoff itself: the loan owed money all the time, so its periods run on without a gap. */
    @Test
    void whenThePayoffIsUndoneThePeriodsRunOnWithoutAGap() {
        startOn(AFTER_THE_PERIOD);
        chargebacksAfterMaturity();
        outstanding("3000");

        underTest.reprocessSchedulePeriods(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-31");
        assertThat(periods).noneMatch(WorkingCapitalLoanDelinquencyRangeSchedule::isStartedByChargeback);
    }

    @Test
    void undoOfTheFirstOfTwoChargebacksStartsThePeriodOnTheSecondOne() {
        startOn(IN_THE_PERIOD);
        chargebacksAfterMaturity(new ChargebackAfterMaturity(AFTER_THE_PERIOD, PAYOFF));
        businessDate(AFTER_THE_PERIOD);

        underTest.reprocessSchedulePeriods(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-30");
    }

    /** The overpayment pays the full chargeback, so the loan still owes nothing. */
    @Test
    void aChargebackThatTheOverpaymentPaysAddsNoPeriods() {
        outstanding("0");
        chargebacksAfterMaturity();
        businessDate(AFTER_THE_PERIOD);

        underTest.reprocessSchedulePeriodsAfterChargeback(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30");
    }

    @Test
    void replayKeepsTheChargebackPeriodAndTheGap() {
        startOn(AFTER_THE_PERIOD);
        businessDate(LocalDate.of(2026, 4, 5));

        underTest.reprocessSchedulePeriods(loan);
        underTest.reprocessSchedulePeriods(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-30", "3: 2026-03-31 - 2026-04-29");
    }

    @Test
    void disabledDelinquencyLeavesTheSchedule() {
        when(classificationService.isDelinquencyDisabled(loan)).thenReturn(true);

        startOn(AFTER_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-30");
        verify(chargebackAfterMaturityResolver, never()).resolve(any());
    }

    private void startOn(final LocalDate chargebackDate) {
        businessDate(chargebackDate);
        chargebacksAfterMaturity(new ChargebackAfterMaturity(chargebackDate, PAYOFF));
        underTest.startPeriodsAtChargebacksAfterMaturity(loan, chargebackDate);
    }

    private void chargebacksAfterMaturity(final ChargebackAfterMaturity... chargebacks) {
        when(chargebackAfterMaturityResolver.resolve(loan)).thenReturn(List.of(chargebacks));
    }

    private void outstanding(final String amount) {
        when(balance.getPrincipalOutstanding()).thenReturn(new BigDecimal(amount));
        when(balance.getTotalOutstanding()).thenReturn(new BigDecimal(amount));
    }

    private void actions(final WorkingCapitalLoanDelinquencyAction... actions) {
        when(actionRepository.findByWorkingCapitalLoanIdOrderById(LOAN_ID)).thenReturn(List.of(actions));
    }

    private static WorkingCapitalLoanDelinquencyAction action(final DelinquencyAction type, final LocalDate startDate,
            final LocalDate endDate) {
        final WorkingCapitalLoanDelinquencyAction action = new WorkingCapitalLoanDelinquencyAction();
        action.setAction(type);
        action.setStartDate(startDate);
        action.setEndDate(endDate);
        return action;
    }

    private void addPeriod(final int number, final LocalDate fromDate, final LocalDate toDate) {
        final WorkingCapitalLoanDelinquencyRangeSchedule period = new WorkingCapitalLoanDelinquencyRangeSchedule();
        period.setLoan(loan);
        period.setPeriodNumber(number);
        period.setFromDate(fromDate);
        period.setToDate(toDate);
        period.setBaseExpectedAmount(new BigDecimal("1000"));
        period.setExpectedAmount(new BigDecimal("1000"));
        period.setPaidAmount(BigDecimal.ZERO);
        period.setOutstandingAmount(new BigDecimal("1000"));
        periods.add(period);
    }

    private void businessDate(final LocalDate date) {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, date)));
    }

    private void assertPeriods(final String... expected) {
        assertThat(periods).extracting(period -> period.getPeriodNumber() + ": " + period.getFromDate() + " - " + period.getToDate())
                .containsExactly(expected);
    }
}
