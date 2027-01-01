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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanStatus;
import org.apache.fineract.portfolio.loanaccount.domain.LoanTransactionType;
import org.apache.fineract.portfolio.workingcapitalloan.data.ChargebackAfterMaturity;
import org.apache.fineract.portfolio.workingcapitalloan.data.TransactionDateAndAmountHolder;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoan;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBalance;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachAction;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachActionType;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanBreachSchedule;
import org.apache.fineract.portfolio.workingcapitalloan.domain.WorkingCapitalLoanPeriodFrequencyType;
import org.apache.fineract.portfolio.workingcapitalloan.mapper.WorkingCapitalLoanBreachScheduleMapper;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBalanceRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBreachActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanBreachScheduleRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanNearBreachActionRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanRepository;
import org.apache.fineract.portfolio.workingcapitalloan.repository.WorkingCapitalLoanTransactionRepository;
import org.apache.fineract.portfolio.workingcapitalloanbreach.domain.WorkingCapitalBreach;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalBreachAmountCalculationType;
import org.apache.fineract.portfolio.workingcapitalloanproduct.domain.WorkingCapitalLoanProductRelatedDetails;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * The breach periods after a chargeback that is dated after the maturity date: 30-day periods from 1 January 2026 with
 * a minimum payment of 1,000. A repayment of 600 pays the loan off in period 1. The repository queries run against the
 * list of periods.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanBreachChargebackAfterMaturityTest {

    private static final Long LOAN_ID = 1L;
    private static final BigDecimal BASE = new BigDecimal("1000");
    private static final LocalDate START = LocalDate.of(2026, 1, 1);
    private static final LocalDate PAYOFF = LocalDate.of(2026, 1, 11);
    private static final LocalDate AFTER_THE_PERIOD = LocalDate.of(2026, 3, 1);
    private static final LocalDate IN_THE_PERIOD = LocalDate.of(2026, 1, 21);

    @Mock
    private WorkingCapitalLoanChargebackAfterMaturityResolver chargebackAfterMaturityResolver;
    @Mock
    private WorkingCapitalLoanChargedBackChargeTracker chargedBackChargeTracker;
    @Mock
    private WorkingCapitalLoanBreachScheduleRepository repository;
    @Mock
    private WorkingCapitalLoanBreachScheduleMapper mapper;
    @Mock
    private WorkingCapitalLoanRepository loanRepository;
    @Mock
    private WorkingCapitalLoanBreachActionRepository breachActionRepository;
    @Mock
    private WorkingCapitalLoanNearBreachActionRepository nearBreachActionRepository;
    @Mock
    private WorkingCapitalLoanTransactionRepository transactionRepository;
    @Mock
    private WorkingCapitalLoanBalanceRepository balanceRepository;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private WorkingCapitalLoanNearBreachEvaluationService nearBreachEvaluationService;
    @Mock
    private WorkingCapitalBreach breach;
    @Mock
    private WorkingCapitalLoanBalance balance;

    private final List<WorkingCapitalLoanBreachSchedule> periods = new ArrayList<>();
    private final NavigableMap<LocalDate, BigDecimal> principalOwed = new TreeMap<>();
    private final WorkingCapitalLoanProductRelatedDetails details = new WorkingCapitalLoanProductRelatedDetails();
    private final WorkingCapitalLoan loan = new WorkingCapitalLoan();
    private WorkingCapitalLoanBreachScheduleServiceImpl underTest;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        underTest = new WorkingCapitalLoanBreachScheduleServiceImpl(repository, mapper, loanRepository, breachActionRepository,
                nearBreachActionRepository, transactionRepository, balanceRepository, businessEventNotifierService,
                new WorkingCapitalLoanActiveBreachResetResolver(breachActionRepository),
                new WorkingCapitalLoanNearBreachRederivation(nearBreachEvaluationService, businessEventNotifierService),
                chargebackAfterMaturityResolver, chargedBackChargeTracker);
        when(breach.getBreachAmount()).thenReturn(BASE);
        when(breach.getBreachAmountCalculationType()).thenReturn(WorkingCapitalBreachAmountCalculationType.FLAT);
        when(breach.getBreachFrequency()).thenReturn(30);
        when(breach.getBreachFrequencyType()).thenReturn(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        details.setBreach(breach);
        loan.setId(LOAN_ID);
        loan.setLoanStatus(LoanStatus.ACTIVE);
        loan.setLoanProductRelatedDetails(details);
        when(balance.getWcLoan()).thenReturn(loan);
        when(balanceRepository.findByWcLoan_Id(LOAN_ID)).thenReturn(Optional.of(balance));
        when(chargebackAfterMaturityResolver.amountOwedByDate(loan)).thenReturn(principalOwed);
        principalOwed.put(START, new BigDecimal("5000"));
        principalOwed.put(PAYOFF, BigDecimal.ZERO);
        outstanding("400");
        repayments(new TransactionDateAndAmountHolder(PAYOFF, new BigDecimal("600")));
        when(nearBreachEvaluationService.resolveParameters(loan)).thenReturn(Optional.empty());

        when(repository.findByLoanIdOrderByPeriodNumberAsc(LOAN_ID)).thenAnswer(invocation -> List.copyOf(periods));
        when(repository.findTopByLoanIdOrderByPeriodNumberDesc(LOAN_ID)).thenAnswer(invocation -> Optional.of(periods.getLast()));
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> {
            final WorkingCapitalLoanBreachSchedule period = invocation.getArgument(0);
            if (!periods.contains(period)) {
                period.setId((long) period.getPeriodNumber());
                periods.add(period);
            }
            return period;
        });
        doAnswer(invocation -> {
            final Iterable<WorkingCapitalLoanBreachSchedule> deleted = invocation.getArgument(0);
            deleted.forEach(periods::remove);
            return null;
        }).when(repository).deleteAll(any());
        when(repository.existsByLoanIdAndPreviousToDateBeforeChargebackIsNotNull(LOAN_ID))
                .thenAnswer(invocation -> periods.stream().anyMatch(WorkingCapitalLoanBreachSchedule::isStartedByChargeback));
        when(repository.saveAllAndFlush(any())).thenAnswer(invocation -> {
            final Iterable<WorkingCapitalLoanBreachSchedule> saved = invocation.getArgument(0);
            saved.forEach(period -> {
                if (!periods.contains(period)) {
                    period.setId((long) period.getPeriodNumber());
                    periods.add(period);
                }
            });
            return List.copyOf(periods);
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        MoneyHelper.clearCacheForTenant("default");
    }

    @Test
    void chargebackAfterTheLastPeriodStartsAPeriodOnItsDateAndLeavesTheGap() {
        paidOffInPeriod1();

        startOn(AFTER_THE_PERIOD, "1200");

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-30");
        assertAmounts(1, "600", "600", "0", false);
        assertAmounts(2, "2200", "0", "2200", null);
        assertThat(periods.getLast().getChargebackAmount()).isEqualByComparingTo("1200");
        assertThat(periods.getLast().getNumberOfDays()).isEqualTo(30);
    }

    @Test
    void settingOffStartsThePeriodWithTheNormalMinimumPayment() {
        details.setChargebackRaisesBreachMinimumPayment(false);
        paidOffInPeriod1();

        startOn(AFTER_THE_PERIOD, "1200");

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-30");
        assertAmounts(2, "1000", "0", "1000", null);
    }

    @Test
    void chargebackInTheLastPeriodCutsThatPeriodWithoutABreach() {
        paidOffInPeriod1();
        period(1).setMinPaymentAmount(BASE);

        startOn(IN_THE_PERIOD, "1200");

        assertPeriods("1: 2026-01-01 - 2026-01-20", "2: 2026-01-21 - 2026-02-19");
        assertThat(period(1).getNumberOfDays()).isEqualTo(20);
        assertAmounts(1, "600", "600", "0", false);
        assertThat(period(2).getPreviousToDateBeforeChargeback()).isEqualTo(LocalDate.of(2026, 1, 30));
    }

    @Test
    void theNewPeriodUsesTheLatestReschedule() {
        final WorkingCapitalLoanBreachAction reschedule = action(1L, WorkingCapitalLoanBreachActionType.RESCHEDULE, START.plusDays(3),
                null);
        reschedule.setFrequency(10);
        reschedule.setFrequencyType(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        reschedule.setMinimumPayment(new BigDecimal("250"));
        reschedule.setMinimumPaymentType(WorkingCapitalBreachAmountCalculationType.FLAT);
        actions(reschedule);
        paidOffInPeriod1();

        startOn(AFTER_THE_PERIOD, "100");

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-10");
        assertThat(periods.getLast().getBaseMinPaymentAmount()).isEqualByComparingTo("250");
        assertAmounts(2, "350", "0", "350", null);
    }

    @Test
    void aLaterPauseReplayKeepsTheGapAndTheStartDate() {
        paidOffInPeriod1();
        startOn(AFTER_THE_PERIOD, "100");
        final WorkingCapitalLoanBreachAction pause = action(2L, WorkingCapitalLoanBreachActionType.PAUSE, START.plusDays(5),
                AFTER_THE_PERIOD.plusDays(4));
        actions(pause);

        underTest.replayForBreachAction(loan, pause);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-04-04");
    }

    @Test
    void aRescheduleDatedInTheGapChangesTheChargebackPeriod() {
        paidOffInPeriod1();
        startOn(AFTER_THE_PERIOD, "100");
        final WorkingCapitalLoanBreachAction reschedule = action(2L, WorkingCapitalLoanBreachActionType.RESCHEDULE,
                AFTER_THE_PERIOD.minusDays(5), null);
        reschedule.setFrequency(20);
        reschedule.setFrequencyType(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        actions(reschedule);

        underTest.replayForBreachAction(loan, reschedule);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-20");
    }

    @Test
    void theUndoOfAnEarlierResetLeavesThePeriods() {
        paidOffInPeriod1();
        startOn(AFTER_THE_PERIOD, "100");

        underTest.restoreSplitPeriod(loan, action(3L, WorkingCapitalLoanBreachActionType.RESET, AFTER_THE_PERIOD, null));

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-30");
    }

    @Test
    void undoOnAPaidOffLoanRestoresTheScheduleAndGeneratesNothing() {
        paidOffInPeriod1();
        startOn(IN_THE_PERIOD, "1200");
        undone();
        outstanding("0");
        businessDate(AFTER_THE_PERIOD);

        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30");
        assertAmounts(1, "600", "600", "0", false);
        assertThat(period(1).getNumberOfDays()).isEqualTo(30);
    }

    /** The undo of the payoff itself: the loan owed money all the time, so its periods run on without a gap. */
    @Test
    void whenThePayoffIsUndoneThePeriodsRunOnWithoutAGap() {
        paidOffInPeriod1();
        startOn(AFTER_THE_PERIOD, "1200");
        chargebacksAfterMaturity();
        repayments();
        principalOwed.remove(PAYOFF);
        outstanding("5000");

        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-31");
        assertAmounts(1, "1000", "0", "1000", true);
        assertThat(periods).noneMatch(WorkingCapitalLoanBreachSchedule::isStartedByChargeback);
    }

    /** The loan was active on the chargeback date. A backdated repayment then paid it off before that date. */
    @Test
    void aBackdatedPayoffStartsThePeriodOfALaterChargeback() {
        businessDate(AFTER_THE_PERIOD);
        paidOffInPeriod1();
        period(1).setMinPaymentAmount(new BigDecimal("1300"));
        period(1).setChargebackAmount(new BigDecimal("300"));
        when(transactionRepository.findActiveChargebackAmounts(LOAN_ID))
                .thenReturn(List.of(new TransactionDateAndAmountHolder(IN_THE_PERIOD, new BigDecimal("300"))));
        principalOwed.put(IN_THE_PERIOD, new BigDecimal("5000"));
        chargebacksAfterMaturity(new ChargebackAfterMaturity(IN_THE_PERIOD, PAYOFF));

        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-20", "2: 2026-01-21 - 2026-02-19", "3: 2026-02-20 - 2026-03-21");
        assertAmounts(1, "600", "600", "0", false);
        assertAmounts(2, "1300", "0", "1300", true);

        chargebacksAfterMaturity();
        principalOwed.remove(PAYOFF);
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-31");
        assertAmounts(1, "1300", "600", "700", true);
    }

    /** A backdated repayment pays the loan off before a chargeback, and a reset already restarted a period after it. */
    @Test
    void aBackdatedPayoffKeepsThePeriodThatAResetStarted() {
        final LocalDate resetDate = LocalDate.of(2026, 1, 26);
        final WorkingCapitalLoanBreachAction reset = action(7L, WorkingCapitalLoanBreachActionType.RESET, resetDate, null);
        reset.setRestartPeriodFromResetDate(true);
        actions(reset);
        paidOffInPeriod1();
        repayments();
        businessDate(resetDate);
        outstanding("5000");
        underTest.splitPeriodAtResetAndReprocess(loan, resetDate);
        assertPeriods("1: 2026-01-01 - 2026-01-25", "2: 2026-01-26 - 2026-02-24");

        repayments(new TransactionDateAndAmountHolder(PAYOFF, new BigDecimal("600")));
        chargebacksAfterMaturity(new ChargebackAfterMaturity(IN_THE_PERIOD, PAYOFF));
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-20", "2: 2026-01-21 - 2026-01-25", "3: 2026-01-26 - 2026-02-24");
        assertThat(periods).extracting(WorkingCapitalLoanBreachSchedule::isReset).containsExactly(false, false, true);

        chargebacksAfterMaturity();
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-25", "2: 2026-01-26 - 2026-02-24");
    }

    @Test
    void aPauseRecordedAfterTheChargebackMovesTheRestoredEndDate() {
        paidOffInPeriod1();
        startOn(IN_THE_PERIOD, "100");
        final WorkingCapitalLoanBreachAction pause = action(2L, WorkingCapitalLoanBreachActionType.PAUSE, LocalDate.of(2026, 1, 25),
                LocalDate.of(2026, 1, 29));
        actions(pause);
        underTest.replayForBreachAction(loan, pause);
        assertPeriods("1: 2026-01-01 - 2026-01-20", "2: 2026-01-21 - 2026-02-24");

        chargebacksAfterMaturity();
        repayments();
        principalOwed.remove(PAYOFF);
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-02-04");
        assertThat(period(1).getNumberOfDays()).isEqualTo(35);
    }

    /** The end date that the period had before the chargeback already contains the earlier actions. */
    @Test
    void anActionRecordedBeforeTheChargebackDoesNotChangeTheRestoredEndDate() {
        final OffsetDateTime recordedOn = OffsetDateTime.parse("2026-01-20T10:00:00Z");
        final WorkingCapitalLoanBreachAction pause = action(2L, WorkingCapitalLoanBreachActionType.PAUSE, LocalDate.of(2026, 1, 12),
                LocalDate.of(2026, 1, 13));
        pause.setCreatedDate(recordedOn);
        actions(pause);
        paidOffInPeriod1();
        period(1).setToDate(LocalDate.of(2026, 2, 2));
        startOn(IN_THE_PERIOD, "100");
        period(2).setCreatedDate(recordedOn.plusDays(1));

        chargebacksAfterMaturity();
        repayments();
        principalOwed.remove(PAYOFF);
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-02-02");
    }

    /** The loan stays paid off, because an earlier repayment covers the difference. */
    @Test
    void aLowerRepaymentLowersTheCapOfThePeriodBeforeTheChargeback() {
        paidOffInPeriod1();
        startOn(IN_THE_PERIOD, "100");
        assertAmounts(1, "600", "600", "0", false);

        repayments(new TransactionDateAndAmountHolder(PAYOFF, new BigDecimal("400")));
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);
        assertAmounts(1, "400", "400", "0", false);

        repayments(new TransactionDateAndAmountHolder(PAYOFF, new BigDecimal("1200")));
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);
        assertAmounts(1, "1000", "1200", "0", false);
    }

    /** The balance limits the period to the 600 paid. The undo of an earlier repayment makes the loan owe 50 more. */
    @Test
    void aRestoredPeriodDemandsNoMoreThanThePrincipalOwedAtItsEnd() {
        paidOffInPeriod1();
        startOn(AFTER_THE_PERIOD, "300", "350");
        chargebacksAfterMaturity();
        principalOwed.put(PAYOFF, new BigDecimal("50"));

        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-31");
        assertAmounts(1, "650", "600", "50", true);

        principalOwed.put(PAYOFF, BigDecimal.ZERO);
        chargebacksAfterMaturity(new ChargebackAfterMaturity(AFTER_THE_PERIOD, PAYOFF));
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-02-28", "3: 2026-03-01 - 2026-03-30");
        assertAmounts(1, "600", "600", "0", false);
        assertAmounts(2, "0", "0", "0", false);
    }

    /** COB created period 2 before a backdated repayment paid the loan off in period 1. */
    @Test
    void aFullPeriodBetweenABackdatedPayoffAndTheChargebackDemandsNothing() {
        final LocalDate chargebackDate = LocalDate.of(2026, 3, 10);
        paidOffInPeriod1();
        businessDate(chargebackDate);
        outstanding("5000");
        underTest.generateNextPeriodIfNeeded(loan, chargebackDate);
        assertAmounts(2, "1000", "0", "1000", null);

        startOn(chargebackDate, "300");

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-01-31 - 2026-03-01", "3: 2026-03-02 - 2026-03-09",
                "4: 2026-03-10 - 2026-04-08");
        assertAmounts(2, "0", "0", "0", false);
        assertAmounts(3, "0", "0", "0", false);
    }

    /** The schedule starts on the creation of the loan, and the disbursement comes after period 1. */
    @Test
    void aPeriodThatEndsBeforeTheDisbursementKeepsItsMinimumPayment() {
        paidOffInPeriod1();
        period(1).setMinPaymentAmount(BASE);
        repayments(new TransactionDateAndAmountHolder(LocalDate.of(2026, 2, 5), new BigDecimal("5000")));
        principalOwed.clear();
        principalOwed.put(LocalDate.of(2026, 2, 2), new BigDecimal("5000"));
        principalOwed.put(LocalDate.of(2026, 2, 5), BigDecimal.ZERO);

        startOn(LocalDate.of(2026, 3, 10), "300");

        assertAmounts(1, "1000", "0", "1000", true);
    }

    @Test
    void nothingIsRemovedWhileTheChargebackIsAfterTheMaturityDate() {
        paidOffInPeriod1();
        startOn(AFTER_THE_PERIOD, "100");

        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);
        underTest.reprocessBreachSchedule(loan);
        underTest.recalculateMinimumPayment(loan);

        assertPeriods("1: 2026-01-01 - 2026-01-30", "2: 2026-03-01 - 2026-03-30");
        assertAmounts(2, "1100", "0", "1100", null);
    }

    /** The repayment is in no period, but it lowers the balance that the open period can demand. */
    @Test
    void aRepaymentInTheGapLowersTheCapOfTheChargebackPeriod() {
        outstanding("400");
        paidOffInPeriod1();
        outstanding("400");
        startOn(AFTER_THE_PERIOD, "400", "400");
        assertAmounts(2, "400", "0", "400", null);
        outstanding("300");

        underTest.applyRepayment(loan, AFTER_THE_PERIOD.minusDays(5), new BigDecimal("100"));

        assertAmounts(1, "600", "600", "0", false);
        assertAmounts(2, "300", "0", "300", null);
    }

    /** The overpayment pays the full chargeback, so the loan still owes nothing. */
    @Test
    void aChargebackThatTheOverpaymentPaysAddsNoPeriods() {
        paidOffInPeriod1();
        outstanding("0");
        businessDate(AFTER_THE_PERIOD);

        underTest.applyChargeback(loan, AFTER_THE_PERIOD);

        assertPeriods("1: 2026-01-01 - 2026-01-30");
    }

    @Test
    void disabledBreachEvaluationLeavesTheSchedule() {
        when(breachActionRepository.isBreachDisabled(LOAN_ID)).thenReturn(true);
        paidOffInPeriod1();

        startOn(AFTER_THE_PERIOD, "1200");

        assertPeriods("1: 2026-01-01 - 2026-01-30");
    }

    private void startOn(final LocalDate chargebackDate, final String amount) {
        startOn(chargebackDate, amount, "5000");
    }

    private void startOn(final LocalDate chargebackDate, final String amount, final String outstanding) {
        businessDate(chargebackDate);
        outstanding(outstanding);
        when(transactionRepository.findActiveChargebackAmounts(LOAN_ID))
                .thenReturn(List.of(new TransactionDateAndAmountHolder(chargebackDate, new BigDecimal(amount))));
        principalOwed.put(chargebackDate, new BigDecimal(outstanding));
        chargebacksAfterMaturity(new ChargebackAfterMaturity(chargebackDate, PAYOFF));
        underTest.syncPeriodsWithChargebacksAfterMaturity(loan);
    }

    private void undone() {
        when(transactionRepository.findActiveChargebackAmounts(LOAN_ID)).thenReturn(List.of());
        principalOwed.tailMap(PAYOFF, false).clear();
        chargebacksAfterMaturity();
    }

    private void chargebacksAfterMaturity(final ChargebackAfterMaturity... chargebacks) {
        when(chargebackAfterMaturityResolver.resolve(loan)).thenReturn(List.of(chargebacks));
    }

    private void repayments(final TransactionDateAndAmountHolder... repayments) {
        when(transactionRepository.fetchTransactionDateAndAmount(LOAN_ID, LoanTransactionType.getRepaymentLikeTransactionTypes()))
                .thenReturn(List.of(repayments));
    }

    private void outstanding(final String amount) {
        when(balance.getPrincipalOutstanding()).thenReturn(new BigDecimal(amount));
        when(balance.getTotalOutstanding()).thenReturn(new BigDecimal(amount));
    }

    private void actions(final WorkingCapitalLoanBreachAction... actions) {
        when(breachActionRepository.findByWorkingCapitalLoanIdOrderById(LOAN_ID)).thenReturn(List.of(actions));
        when(breachActionRepository.findByWorkingCapitalLoanIdAndActionOrderByIdDesc(LOAN_ID,
                WorkingCapitalLoanBreachActionType.RESCHEDULE)).thenReturn(
                        List.of(actions).stream().filter(action -> action.getAction() == WorkingCapitalLoanBreachActionType.RESCHEDULE)
                                .toList());
    }

    private static WorkingCapitalLoanBreachAction action(final Long id, final WorkingCapitalLoanBreachActionType type,
            final LocalDate startDate, final LocalDate endDate) {
        final WorkingCapitalLoanBreachAction action = new WorkingCapitalLoanBreachAction();
        action.setId(id);
        action.setAction(type);
        action.setStartDate(startDate);
        action.setEndDate(endDate);
        return action;
    }

    /** The cap of the payoff lowered the minimum payment to the amount that was paid. */
    private void paidOffInPeriod1() {
        final WorkingCapitalLoanBreachSchedule period = new WorkingCapitalLoanBreachSchedule();
        period.setId(1L);
        period.setLoan(loan);
        period.setPeriodNumber(1);
        period.setFromDate(START);
        period.setToDate(START.plusDays(29));
        period.setNumberOfDays(30);
        period.setBaseMinPaymentAmount(BASE);
        period.setMinPaymentAmount(new BigDecimal("600"));
        period.setPaidAmount(new BigDecimal("600"));
        period.setOutstandingAmount(BigDecimal.ZERO);
        period.setBreach(false);
        periods.add(period);
    }

    private WorkingCapitalLoanBreachSchedule period(final int number) {
        return periods.get(number - 1);
    }

    private void businessDate(final LocalDate date) {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, date)));
    }

    private void assertPeriods(final String... expected) {
        assertThat(periods).extracting(period -> period.getPeriodNumber() + ": " + period.getFromDate() + " - " + period.getToDate())
                .containsExactly(expected);
    }

    private void assertAmounts(final int number, final String minimum, final String paid, final String outstanding,
            final Boolean breached) {
        final WorkingCapitalLoanBreachSchedule period = period(number);
        assertThat(period.getMinPaymentAmount()).isEqualByComparingTo(minimum);
        assertThat(period.getPaidAmount()).isEqualByComparingTo(paid);
        assertThat(period.getOutstandingAmount()).isEqualByComparingTo(outstanding);
        assertThat(period.getBreach()).isEqualTo(breached);
    }
}
