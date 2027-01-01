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

import static org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType.BUSINESS_DATE;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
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

/** Real schedule and reset services over an in-memory schedule repository, so deletes and regenerations take effect. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WorkingCapitalLoanBreachResetFlagDerivationTest {

    private static final Long LOAN_ID = 1L;
    private static final int HALF_UP_ROUNDING_MODE = 4;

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

    private WorkingCapitalLoanBreachScheduleServiceImpl scheduleService;
    private WorkingCapitalLoanBreachResetServiceImpl resetService;
    private WorkingCapitalLoan loan;
    private WorkingCapitalLoanBalance balance;
    private FineractPlatformTenant originalTenant;
    private final List<WorkingCapitalLoanBreachSchedule> schedule = new ArrayList<>();

    @BeforeEach
    void setUp() {
        originalTenant = ThreadLocalContextUtil.getTenant();
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        MoneyHelper.initializeTenantRoundingMode("default", HALF_UP_ROUNDING_MODE);
        final WorkingCapitalLoanActiveBreachResetResolver resolver = new WorkingCapitalLoanActiveBreachResetResolver(
                breachActionRepository);
        scheduleService = new WorkingCapitalLoanBreachScheduleServiceImpl(repository, mapper, loanRepository, breachActionRepository,
                nearBreachActionRepository, transactionRepository, balanceRepository, businessEventNotifierService, resolver,
                new WorkingCapitalLoanNearBreachRederivation(nearBreachEvaluationService, businessEventNotifierService),
                chargebackAfterMaturityResolver, chargedBackChargeTracker);
        resetService = new WorkingCapitalLoanBreachResetServiceImpl(scheduleService, resolver);
        loan = new WorkingCapitalLoan();
        loan.setId(LOAN_ID);
        balance = WorkingCapitalLoanBalance.createFor(loan);
        balance.setPrincipal(BigDecimal.valueOf(10_000));
        lenient().when(breachActionRepository.isBreachDisabled(anyLong())).thenReturn(false);
        when(breachActionRepository.findByWorkingCapitalLoanIdAndActionOrderByIdDesc(anyLong(), any())).thenReturn(List.of());
        when(balanceRepository.findByWcLoan_Id(LOAN_ID)).thenReturn(Optional.of(balance));
        when(repository.findByLoanIdOrderByPeriodNumberAsc(LOAN_ID)).thenAnswer(inv -> sorted());
        when(repository.findTopByLoanIdOrderByPeriodNumberDesc(LOAN_ID))
                .thenAnswer(inv -> sorted().isEmpty() ? Optional.empty() : Optional.of(sorted().getLast()));
        when(repository.saveAllAndFlush(any())).thenAnswer(inv -> {
            final List<WorkingCapitalLoanBreachSchedule> saved = inv.getArgument(0);
            schedule.addAll(saved);
            return saved;
        });
        lenient().doAnswer(inv -> {
            final Iterable<WorkingCapitalLoanBreachSchedule> gone = inv.getArgument(0);
            gone.forEach(schedule::remove);
            return null;
        }).when(repository).deleteAll(any());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.setTenant(originalTenant);
        MoneyHelper.clearCacheForTenant("default");
    }

    private List<WorkingCapitalLoanBreachSchedule> sorted() {
        return new ArrayList<>(
                schedule.stream().sorted(Comparator.comparingInt(WorkingCapitalLoanBreachSchedule::getPeriodNumber)).toList());
    }

    private void businessDate(final LocalDate date) {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BUSINESS_DATE, date)));
    }

    private void givenBreachConfig(final int frequency) {
        givenBreachConfig(frequency, 0);
    }

    private void givenBreachConfig(final int frequency, final int graceDays) {
        final WorkingCapitalBreach breachConfig = new WorkingCapitalBreach();
        breachConfig.setBreachFrequency(frequency);
        breachConfig.setBreachFrequencyType(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        breachConfig.setBreachAmountCalculationType(WorkingCapitalBreachAmountCalculationType.FLAT);
        breachConfig.setBreachAmount(BigDecimal.valueOf(100));
        final WorkingCapitalLoanProductRelatedDetails details = new WorkingCapitalLoanProductRelatedDetails();
        details.setBreach(breachConfig);
        details.setBreachGraceDays(graceDays);
        loan.setLoanProductRelatedDetails(details);
    }

    private WorkingCapitalLoanBreachSchedule period(final int number, final LocalDate from, final LocalDate to, final boolean reset) {
        final WorkingCapitalLoanBreachSchedule p = new WorkingCapitalLoanBreachSchedule();
        p.setLoan(loan);
        p.setPeriodNumber(number);
        p.setFromDate(from);
        p.setToDate(to);
        p.setNumberOfDays((int) (to.toEpochDay() - from.toEpochDay() + 1));
        p.setBaseMinPaymentAmount(BigDecimal.valueOf(100));
        p.setMinPaymentAmount(BigDecimal.valueOf(100));
        p.setPaidAmount(BigDecimal.ZERO);
        p.setOutstandingAmount(BigDecimal.valueOf(100));
        p.setReset(reset);
        schedule.add(p);
        return p;
    }

    private WorkingCapitalLoanBreachAction action(final long id, final WorkingCapitalLoanBreachActionType type, final LocalDate start) {
        final WorkingCapitalLoanBreachAction a = new WorkingCapitalLoanBreachAction();
        a.setId(id);
        a.setAction(type);
        a.setStartDate(start);
        return a;
    }

    private WorkingCapitalLoanBreachAction restartReset(final long id, final LocalDate date) {
        final WorkingCapitalLoanBreachAction r = action(id, WorkingCapitalLoanBreachActionType.RESET, date);
        r.setRestartPeriodFromResetDate(true);
        return r;
    }

    private WorkingCapitalLoanBreachAction pause(final long id, final LocalDate start, final LocalDate end) {
        final WorkingCapitalLoanBreachAction p = action(id, WorkingCapitalLoanBreachActionType.PAUSE, start);
        p.setEndDate(end);
        return p;
    }

    private void givenActions(final WorkingCapitalLoanBreachAction... actions) {
        when(breachActionRepository.findByWorkingCapitalLoanIdOrderById(LOAN_ID)).thenReturn(List.of(actions));
    }

    private WorkingCapitalLoanBreachSchedule periodContaining(final LocalDate date) {
        return sorted().stream().filter(p -> !p.getFromDate().isAfter(date) && !p.getToDate().isBefore(date)).findFirst().orElseThrow();
    }

    private String dump() {
        final StringBuilder sb = new StringBuilder();
        sorted().forEach(p -> sb.append(String.format("P%d [%s..%s] days=%d reset=%s outstanding=%s%n", p.getPeriodNumber(),
                p.getFromDate(), p.getToDate(), p.getNumberOfDays(), p.isReset(), p.getOutstandingAmount())));
        sb.append("pastDue=").append(balance.getBreachPastDueAmount());
        return sb.toString();
    }

    /**
     * The pause recalculation rebuilds the geometry from the natural lengths, so it has to reproduce the cut the
     * restart reset made. Otherwise period 2 stretches back to its full 60 days, swallows the restarted period and
     * drags the reset flag with it.
     */
    @Test
    void pauseAfterRestartReset_keepsTheSplitAndExtendsOnlyTheRestartedPeriod() {
        givenBreachConfig(60);
        businessDate(LocalDate.of(2026, 7, 1));
        final LocalDate resetDate = LocalDate.of(2026, 4, 15);
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), false);
        period(2, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 4, 14), false);
        period(3, resetDate, LocalDate.of(2026, 6, 13), true);
        final WorkingCapitalLoanBreachAction pause = pause(2L, LocalDate.of(2026, 4, 20), LocalDate.of(2026, 4, 29));
        givenActions(restartReset(1L, resetDate), pause);

        scheduleService.replayForBreachAction(loan, pause);

        final String state = dump();
        final WorkingCapitalLoanBreachSchedule holdingReset = periodContaining(resetDate);
        assertAll(state, //
                () -> assertEquals(3, holdingReset.getPeriodNumber(), "the restarted period 3 still holds the reset date"),
                () -> assertTrue(holdingReset.isReset(), "period holding the reset date is flagged"),
                () -> assertEquals(1, sorted().stream().filter(WorkingCapitalLoanBreachSchedule::isReset).count(), "one flag"),
                () -> assertEquals(LocalDate.of(2026, 4, 14), sorted().get(1).getToDate(),
                        "the cut the reset made on period 2 survives the pause"),
                () -> assertEquals(LocalDate.of(2026, 6, 23), sorted().get(2).getToDate(),
                        "only the restarted period absorbs the 10 paused days"),
                () -> assertEquals(0, BigDecimal.valueOf(100).compareTo(balance.getBreachPastDueAmount()),
                        "past due anchored on the restarted period 3, ended unpaid on 06-23"));
    }

    /**
     * The rebuild from the start, taken when an action sits behind later ones on the timeline. A pause recorded inside
     * the period before the restart reset re-extends that period on every such replay, so the cut has to be applied
     * after the pauses. Cutting first lets the earlier pause re-open it: period 2 ends on 01-15 and swallows the reset
     * date instead of stopping on 01-11.
     */
    @Test
    void pauseBehindLaterActions_rebuildsFromTheStartWithoutReopeningTheCut() {
        givenBreachConfig(6);
        businessDate(LocalDate.of(2026, 1, 14));
        final LocalDate resetDate = LocalDate.of(2026, 1, 12);
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 6), false);
        period(2, LocalDate.of(2026, 1, 7), LocalDate.of(2026, 1, 11), false);
        period(3, resetDate, LocalDate.of(2026, 1, 17), true);
        final WorkingCapitalLoanBreachAction earlierPause = pause(1L, LocalDate.of(2026, 1, 9), LocalDate.of(2026, 1, 10));
        givenActions(earlierPause, restartReset(2L, resetDate), pause(3L, resetDate, LocalDate.of(2026, 1, 13)));

        scheduleService.replayForBreachAction(loan, earlierPause);

        final String state = dump();
        final WorkingCapitalLoanBreachSchedule holdingReset = periodContaining(resetDate);
        assertAll(state, //
                () -> assertEquals(LocalDate.of(2026, 1, 11), sorted().get(1).getToDate(),
                        "the pause recorded before the reset must not re-open the cut"),
                () -> assertEquals(LocalDate.of(2026, 1, 19), sorted().get(2).getToDate(),
                        "only the restarted period absorbs the 2 days of the pause recorded on the reset date"),
                () -> assertEquals(3, holdingReset.getPeriodNumber(), "the restarted period 3 still holds the reset date"),
                () -> assertTrue(holdingReset.isReset(), "period holding the reset date is flagged"),
                () -> assertEquals(1, sorted().stream().filter(WorkingCapitalLoanBreachSchedule::isReset).count(), "one flag"));
    }

    @Test
    void undoOfStackedRestartResets_flagsTheEarlierReset() {
        givenBreachConfig(30);
        final WorkingCapitalLoanBreachAction resetA = restartReset(1L, LocalDate.of(2026, 5, 20));
        final WorkingCapitalLoanBreachAction resetB = restartReset(2L, LocalDate.of(2026, 6, 10));
        final WorkingCapitalLoanBreachAction undoB = action(3L, WorkingCapitalLoanBreachActionType.UNDO_RESET, LocalDate.of(2026, 6, 15));
        period(1, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), false);
        period(2, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 19), false);
        period(3, LocalDate.of(2026, 5, 20), LocalDate.of(2026, 6, 9), true);
        period(4, LocalDate.of(2026, 6, 10), LocalDate.of(2026, 7, 9), true);
        givenActions(resetA, resetB, undoB);
        businessDate(LocalDate.of(2026, 6, 15));

        resetService.undoResetBreach(loan, undoB, List.of(resetA, resetB));

        final String state = dump();
        assertAll(state, //
                () -> assertTrue(periodContaining(LocalDate.of(2026, 5, 20)).isReset(), "P3 holding A flagged"),
                () -> assertEquals(1, sorted().stream().filter(WorkingCapitalLoanBreachSchedule::isReset).count(), "one flag"));
    }

    private WorkingCapitalLoanBreachAction plainReset(final long id, final LocalDate date) {
        return action(id, WorkingCapitalLoanBreachActionType.RESET, date);
    }

    private WorkingCapitalLoanBreachAction undo(final long id, final LocalDate date) {
        return action(id, WorkingCapitalLoanBreachActionType.UNDO_RESET, date);
    }

    private List<Boolean> flags() {
        return sorted().stream().map(WorkingCapitalLoanBreachSchedule::isReset).toList();
    }

    @Test
    void plainReset_flagsTheActionDatePeriodOnlyAndKeepsItsValues() {
        givenBreachConfig(30);
        businessDate(LocalDate.of(2026, 4, 20));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), false);
        final WorkingCapitalLoanBreachSchedule actionDatePeriod = period(2, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), false);
        actionDatePeriod.setPaidAmount(BigDecimal.valueOf(40));
        actionDatePeriod.setOutstandingAmount(BigDecimal.valueOf(60));
        actionDatePeriod.setBreach(Boolean.TRUE);
        period(3, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31), false);
        final WorkingCapitalLoanBreachAction reset = plainReset(1L, LocalDate.of(2026, 4, 15));
        givenActions(reset);

        resetService.resetBreach(loan, reset);

        assertAll(dump(), //
                () -> assertEquals(List.of(false, true, false), flags()),
                () -> assertEquals(0, BigDecimal.valueOf(40).compareTo(actionDatePeriod.getPaidAmount())),
                () -> assertEquals(0, BigDecimal.valueOf(60).compareTo(actionDatePeriod.getOutstandingAmount())),
                () -> assertEquals(Boolean.valueOf(true), actionDatePeriod.getBreach()));
    }

    @Test
    void stackedPlainResets_keepTheEarlierActiveResetFlagged() {
        givenBreachConfig(60);
        businessDate(LocalDate.of(2026, 4, 15));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), false);
        period(2, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 4, 30), false);
        final WorkingCapitalLoanBreachAction latest = plainReset(2L, LocalDate.of(2026, 4, 15));
        givenActions(plainReset(1L, LocalDate.of(2026, 2, 20)), latest);

        resetService.resetBreach(loan, latest);

        assertEquals(List.of(true, true), flags(), dump());
    }

    @Test
    void plainReset_anEarlierUndoneResetDoesNotFlagItsPeriod() {
        givenBreachConfig(60);
        businessDate(LocalDate.of(2026, 4, 15));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), true);
        period(2, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 4, 30), false);
        final WorkingCapitalLoanBreachAction latest = plainReset(3L, LocalDate.of(2026, 4, 15));
        givenActions(plainReset(1L, LocalDate.of(2026, 2, 20)), undo(2L, LocalDate.of(2026, 2, 25)), latest);

        resetService.resetBreach(loan, latest);

        assertEquals(List.of(false, true), flags(), dump());
    }

    @Test
    void plainReset_datedAfterTheLastPeriod_flagsTheLastPeriodUntilTheContainingPeriodIsGenerated() {
        givenBreachConfig(60);
        businessDate(LocalDate.of(2026, 5, 5));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), false);
        period(2, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 4, 30), false);
        final WorkingCapitalLoanBreachAction reset = plainReset(1L, LocalDate.of(2026, 5, 5));
        givenActions(reset);

        resetService.resetBreach(loan, reset);

        assertAll(dump(), //
                () -> assertEquals(List.of(false, true), flags()),
                () -> assertEquals(0, BigDecimal.valueOf(100).compareTo(balance.getBreachPastDueAmount())));

        scheduleService.generateNextPeriodIfNeeded(loan, LocalDate.of(2026, 5, 5));
        scheduleService.recalculatePastDueAmount(loan);

        assertAll(dump(), //
                () -> assertEquals(List.of(false, false, true), flags()),
                () -> assertEquals(LocalDate.of(2026, 5, 1), periodContaining(reset.getStartDate()).getFromDate()),
                () -> assertEquals(0, BigDecimal.ZERO.compareTo(balance.getBreachPastDueAmount())));
    }

    @Test
    void rescheduleAfterABackwardsBusinessDateMove_movesTheFlagWithTheResetDate() {
        givenBreachConfig(30);
        businessDate(LocalDate.of(2026, 5, 5));
        period(1, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), false);
        final WorkingCapitalLoanBreachSchedule current = period(2, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 30), true);
        final WorkingCapitalLoanBreachSchedule future = period(3, LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 29), false);
        final WorkingCapitalLoanBreachAction reset = plainReset(1L, LocalDate.of(2026, 5, 20));
        final WorkingCapitalLoanBreachAction reschedule = action(2L, WorkingCapitalLoanBreachActionType.RESCHEDULE,
                LocalDate.of(2026, 5, 5));
        reschedule.setFrequency(10);
        reschedule.setFrequencyType(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        givenActions(reset, reschedule);
        when(breachActionRepository.findByWorkingCapitalLoanIdAndActionOrderByIdDesc(LOAN_ID,
                WorkingCapitalLoanBreachActionType.RESCHEDULE)).thenReturn(List.of(reschedule));
        when(repository.findCurrentOpenPeriod(LOAN_ID, LocalDate.of(2026, 5, 5))).thenReturn(Optional.of(current));

        scheduleService.replayForBreachAction(loan, reschedule);

        assertAll(dump(), //
                () -> assertEquals(LocalDate.of(2026, 5, 10), current.getToDate()),
                () -> assertEquals(LocalDate.of(2026, 5, 20), future.getToDate()), () -> assertEquals(List.of(false, false, true), flags()),
                () -> assertEquals(0, BigDecimal.ZERO.compareTo(balance.getBreachPastDueAmount())));
    }

    @Test
    void undoOfAPlainReset_liftsTheFlagOfTheResetPeriodNotOfTheUndoDatePeriod() {
        givenBreachConfig(30);
        businessDate(LocalDate.of(2026, 5, 20));
        period(1, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), true);
        period(2, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31), false);
        final WorkingCapitalLoanBreachAction reset = plainReset(1L, LocalDate.of(2026, 4, 15));
        final WorkingCapitalLoanBreachAction undo = undo(2L, LocalDate.of(2026, 5, 20));
        givenActions(reset, undo);

        resetService.undoResetBreach(loan, undo, List.of(reset));

        assertAll(dump(), //
                () -> assertEquals(List.of(false, false), flags()),
                () -> assertEquals(0, BigDecimal.valueOf(100).compareTo(balance.getBreachPastDueAmount()),
                        "past due covers the ended period 1 again once its reset is undone"));
    }

    @Test
    void undoOfStackedPlainResets_popsOnlyTheLatestAndKeepsTheEarlierFlag() {
        givenBreachConfig(60);
        businessDate(LocalDate.of(2026, 4, 15));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), true);
        period(2, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 4, 30), true);
        final WorkingCapitalLoanBreachAction earlier = plainReset(1L, LocalDate.of(2026, 2, 20));
        final WorkingCapitalLoanBreachAction latest = plainReset(2L, LocalDate.of(2026, 4, 15));
        final WorkingCapitalLoanBreachAction undo = undo(3L, LocalDate.of(2026, 4, 15));
        givenActions(earlier, latest, undo);

        resetService.undoResetBreach(loan, undo, List.of(earlier, latest));

        assertEquals(List.of(true, false), flags(), dump());
    }

    @Test
    void undoWithoutAnActiveReset_clearsEveryFlagAndRecalculatesThePastDueAmount() {
        givenBreachConfig(60);
        businessDate(LocalDate.of(2026, 4, 20));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1), true);
        period(2, LocalDate.of(2026, 3, 2), LocalDate.of(2026, 4, 30), false);
        final WorkingCapitalLoanBreachAction undo = undo(1L, LocalDate.of(2026, 4, 20));
        givenActions(undo);

        resetService.undoResetBreach(loan, undo, List.of());

        assertAll(dump(), //
                () -> assertEquals(List.of(false, false), flags()),
                () -> assertEquals(0, BigDecimal.valueOf(100).compareTo(balance.getBreachPastDueAmount())));
    }

    /**
     * A reschedule is replayed like any other action. The periods that closed under the earlier frequency keep it, the
     * period the reschedule lands on and the ones after it take the new one, and the pauses they meet still move their
     * due dates out. Resolving the whole schedule against the latest frequency instead would stretch period 1, which
     * expired weeks before the reschedule was even requested.
     */
    @Test
    void reschedule_keepsTheClosedPeriodsAndThePausesOfTheOnesItReaches() {
        givenBreachConfig(30);
        businessDate(LocalDate.of(2026, 5, 5));
        period(1, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), false);
        period(2, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 30), false);
        // period 3 already carries the 5 days of the pause, as the replay of the pause left it
        period(3, LocalDate.of(2026, 5, 31), LocalDate.of(2026, 7, 4), false);
        final WorkingCapitalLoanBreachAction pause = pause(1L, LocalDate.of(2026, 6, 10), LocalDate.of(2026, 6, 14));
        final WorkingCapitalLoanBreachAction reschedule = action(2L, WorkingCapitalLoanBreachActionType.RESCHEDULE,
                LocalDate.of(2026, 5, 5));
        reschedule.setFrequency(40);
        reschedule.setFrequencyType(WorkingCapitalLoanPeriodFrequencyType.DAYS);
        givenActions(pause, reschedule);
        when(breachActionRepository.findByWorkingCapitalLoanIdAndActionOrderByIdDesc(LOAN_ID,
                WorkingCapitalLoanBreachActionType.RESCHEDULE)).thenReturn(List.of(reschedule));

        scheduleService.replayForBreachAction(loan, reschedule);

        assertBounds(periodNumber(1), LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), 30);
        assertBounds(periodNumber(2), LocalDate.of(2026, 5, 1), LocalDate.of(2026, 6, 9), 40);
        assertBounds(periodNumber(3), LocalDate.of(2026, 6, 10), LocalDate.of(2026, 7, 24), 45);

        final String afterTheReschedule = dump();
        scheduleService.replayForBreachAction(loan, pause);
        assertEquals(afterTheReschedule, dump(), "replaying again must land on the same schedule");
    }

    /**
     * Nothing on the timeline comes after this pause, so the periods before the one it lands on cannot have moved and
     * are left exactly as the earlier actions settled them - period 2 keeps the 3 days a reset gave it instead of being
     * stretched back to the frequency.
     */
    @Test
    void lastActionOnTheTimeline_replaysOnlyFromThePeriodItLandsOn() {
        givenBreachConfig(6);
        businessDate(LocalDate.of(2026, 1, 20));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 6), false);
        period(2, LocalDate.of(2026, 1, 7), LocalDate.of(2026, 1, 9), false);
        period(3, LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 15), false);
        final WorkingCapitalLoanBreachAction pause = pause(1L, LocalDate.of(2026, 1, 11), LocalDate.of(2026, 1, 12));
        givenActions(pause);

        scheduleService.replayForBreachAction(loan, pause);

        assertBounds(periodNumber(2), LocalDate.of(2026, 1, 7), LocalDate.of(2026, 1, 9), 3);
        assertBounds(periodNumber(3), LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 17), 8);
    }

    /**
     * The same pause, now behind a later one on the timeline: the actions after it have to be re-derived over the
     * geometry it changes, so the schedule is rebuilt from the start and period 2 takes its natural length back.
     */
    @Test
    void actionBehindALaterOne_rebuildsTheScheduleFromTheStart() {
        givenBreachConfig(6);
        businessDate(LocalDate.of(2026, 1, 20));
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 6), false);
        period(2, LocalDate.of(2026, 1, 7), LocalDate.of(2026, 1, 9), false);
        period(3, LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 15), false);
        final WorkingCapitalLoanBreachAction pause = pause(1L, LocalDate.of(2026, 1, 11), LocalDate.of(2026, 1, 12));
        givenActions(pause, pause(2L, LocalDate.of(2026, 1, 20), LocalDate.of(2026, 1, 21)));

        scheduleService.replayForBreachAction(loan, pause);

        assertBounds(periodNumber(1), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 6), 6);
        assertBounds(periodNumber(2), LocalDate.of(2026, 1, 7), LocalDate.of(2026, 1, 14), 8);
        assertBounds(periodNumber(3), LocalDate.of(2026, 1, 15), LocalDate.of(2026, 1, 22), 8);
    }

    private WorkingCapitalLoanBreachSchedule periodNumber(final int number) {
        return sorted().stream().filter(p -> p.getPeriodNumber() == number).findFirst().orElseThrow();
    }

    private void assertBounds(final WorkingCapitalLoanBreachSchedule period, final LocalDate from, final LocalDate to, final int days) {
        assertAll(dump(), //
                () -> assertEquals(from, period.getFromDate()), //
                () -> assertEquals(to, period.getToDate()), //
                () -> assertEquals(days, period.getNumberOfDays().intValue()));
    }

    /** Grace 3, frequency 60, pause 02-10..02-14: the pause re-dating and the undo restore agree on period 1's end. */
    @Test
    void undoAfterAPauseOnAGraceDaysLoan_restoresThePauseAndGraceExtendedFirstPeriod() {
        givenBreachConfig(60, 3);
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 4), false);
        final WorkingCapitalLoanBreachAction pause = pause(1L, LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 14));
        givenActions(pause);
        businessDate(LocalDate.of(2026, 2, 15));
        scheduleService.replayForBreachAction(loan, pause);
        assertBounds(periodNumber(1), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 9), 68);

        final WorkingCapitalLoanBreachAction reset = restartReset(2L, LocalDate.of(2026, 2, 20));
        givenActions(pause, reset);
        businessDate(LocalDate.of(2026, 2, 20));
        resetService.resetBreach(loan, reset);
        assertBounds(periodNumber(1), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 19), 50);
        assertBounds(periodNumber(2), LocalDate.of(2026, 2, 20), LocalDate.of(2026, 4, 20), 60);

        final WorkingCapitalLoanBreachAction undo = undo(3L, LocalDate.of(2026, 2, 20));
        givenActions(pause, reset, undo);
        resetService.undoResetBreach(loan, undo, List.of(pause, reset));

        assertAll(dump(), //
                () -> assertEquals(1, sorted().size()), //
                () -> assertBounds(periodNumber(1), LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 9), 68), //
                () -> assertEquals(List.of(false), flags()));
    }

    /** After the same pause, a restart reset on period 2's first day splits nothing, so its undo is flag-only. */
    @Test
    void undoOfANoSplitResetAfterAPauseOnAGraceDaysLoan_leavesTheScheduleUntouched() {
        givenBreachConfig(60, 3);
        period(1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 4), false);
        final WorkingCapitalLoanBreachAction pause = pause(1L, LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 14));
        givenActions(pause);
        businessDate(LocalDate.of(2026, 2, 15));
        scheduleService.replayForBreachAction(loan, pause);
        scheduleService.generateNextPeriodIfNeeded(loan, LocalDate.of(2026, 3, 10));
        final WorkingCapitalLoanBreachSchedule first = periodNumber(1);
        final WorkingCapitalLoanBreachSchedule second = periodNumber(2);
        assertBounds(second, LocalDate.of(2026, 3, 10), LocalDate.of(2026, 5, 8), 60);

        final WorkingCapitalLoanBreachAction reset = restartReset(2L, LocalDate.of(2026, 3, 10));
        givenActions(pause, reset);
        businessDate(LocalDate.of(2026, 3, 10));
        resetService.resetBreach(loan, reset);
        assertEquals(List.of(false, true), flags(), dump());

        final WorkingCapitalLoanBreachAction undo = undo(3L, LocalDate.of(2026, 3, 10));
        givenActions(pause, reset, undo);
        resetService.undoResetBreach(loan, undo, List.of(pause, reset));

        assertAll(dump(), //
                () -> assertEquals(List.of(first, second), sorted(), "the rows stay, nothing is deleted or recreated"), //
                () -> assertBounds(first, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 9), 68), //
                () -> assertBounds(second, LocalDate.of(2026, 3, 10), LocalDate.of(2026, 5, 8), 60), //
                () -> assertEquals(List.of(false, false), flags()), //
                () -> assertEquals(0, BigDecimal.valueOf(100).compareTo(balance.getBreachPastDueAmount()),
                        "period 1 ended unpaid on 03-09, so it is past due again once the reset is undone"));
    }
}
