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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.dataqueries.service.EntityDatatableChecksWritePlatformService;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.junit.context.WithTenantContext;
import org.apache.fineract.junit.context.WithTenantContextExtension;
import org.apache.fineract.portfolio.account.domain.AccountAssociationsRepository;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.fineract.portfolio.calendar.domain.CalendarFrequencyType;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstance;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.calendar.domain.CalendarRepository;
import org.apache.fineract.portfolio.calendar.domain.CalendarType;
import org.apache.fineract.portfolio.calendar.service.CalendarReadPlatformService;
import org.apache.fineract.portfolio.calendar.service.CalendarUtils;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.data.ScheduleGeneratorDTO;
import org.apache.fineract.portfolio.loanaccount.domain.GLIMAccountInfoRepository;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanLifecycleStateMachine;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepository;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.loanschedule.domain.DefaultScheduledDateGenerator;
import org.apache.fineract.portfolio.loanaccount.loanschedule.service.LoanScheduleAssembler;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationTransitionValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanApplicationValidator;
import org.apache.fineract.portfolio.loanaccount.serialization.LoanDownPaymentTransactionValidator;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRelatedDetail;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepositoryWrapper;
import org.apache.fineract.portfolio.savings.service.GSIMReadPlatformService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith({ MockitoExtension.class, WithTenantContextExtension.class })
@MockitoSettings(strictness = Strictness.LENIENT)
class LoanApplicationWritePlatformServiceJpaRepositoryImplModifyCalendarTest {

    private static final Long LOAN_ID = 7L;
    private static final LocalDate DISBURSEMENT = LocalDate.of(2026, 11, 18);
    private static final int SECOND = 2;
    private static final int THIRD = 3;
    private static final int TUESDAY = 2;
    private static final int FRIDAY = 5;
    private static final String NONE = "none";

    @Mock
    private PlatformSecurityContext context;
    @Mock
    private LoanApplicationTransitionValidator loanApplicationTransitionValidator;
    @Mock
    private LoanApplicationValidator loanApplicationValidator;
    @Mock
    private LoanRepositoryWrapper loanRepositoryWrapper;
    @Mock
    private NoteRepository noteRepository;
    @Mock
    private LoanAssembler loanAssembler;
    @Mock
    private CalendarRepository calendarRepository;
    @Mock
    private CalendarInstanceRepository calendarInstanceRepository;
    @Mock
    private SavingsAccountRepositoryWrapper savingsAccountRepository;
    @Mock
    private AccountAssociationsRepository accountAssociationsRepository;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private LoanScheduleAssembler loanScheduleAssembler;
    @Mock
    private LoanUtilService loanUtilService;
    @Mock
    private CalendarReadPlatformService calendarReadPlatformService;
    @Mock
    private EntityDatatableChecksWritePlatformService entityDatatableChecksWritePlatformService;
    @Mock
    private GLIMAccountInfoRepository glimRepository;
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private GSIMReadPlatformService gsimReadPlatformService;
    @Mock
    private LoanLifecycleStateMachine loanLifecycleStateMachine;
    @Mock
    private LoanAccrualsProcessingService loanAccrualsProcessingService;
    @Mock
    private LoanDownPaymentTransactionValidator loanDownPaymentTransactionValidator;
    @Mock
    private LoanScheduleService loanScheduleService;
    @Mock
    private LoanOriginatorLinkingService loanOriginatorLinkingService;
    @Mock
    private LoanDownPaymentFeeEventNotifier loanDownPaymentFeeEventNotifier;
    @Mock
    private LoanChargeService loanChargeService;
    @Mock
    private Loan loan;
    @Mock
    private JsonCommand command;

    @InjectMocks
    private LoanApplicationWritePlatformServiceJpaRepositoryImpl underTest;

    private CalendarInstance storedCalendarInstance;
    private final List<String> calendarsSeenByScheduleBuilder = new ArrayList<>();
    private final List<String> calendarsOfRegeneratedSchedules = new ArrayList<>();

    @BeforeEach
    void setUp() {
        final LoanProductRelatedDetail terms = mock(LoanProductRelatedDetail.class);
        when(terms.getRepaymentPeriodFrequencyType()).thenReturn(PeriodFrequencyType.MONTHS);
        when(terms.getRepayEvery()).thenReturn(1);
        when(loan.getId()).thenReturn(LOAN_ID);
        when(loan.getLoanProductRelatedDetail()).thenReturn(terms);
        when(loan.getExpectedDisbursedOnLocalDate()).thenReturn(DISBURSEMENT);
        when(loan.getExternalId()).thenReturn(ExternalId.empty());
        when(loanRepositoryWrapper.findOneWithNotFoundDetection(LOAN_ID, true)).thenReturn(loan);
        when(loanRepository.saveAndFlush(loan)).thenReturn(loan);

        when(calendarInstanceRepository.findByEntityIdAndEntityTypeId(LOAN_ID, CalendarEntityType.LOANS.getValue()))
                .thenAnswer(invocation -> storedCalendarInstance == null ? List.of() : List.of(storedCalendarInstance));
        when(calendarInstanceRepository.findCalendarInstanceByEntityId(LOAN_ID, CalendarEntityType.LOANS.getValue()))
                .thenAnswer(invocation -> storedCalendarInstance);
        when(calendarReadPlatformService.isCalendarAssociatedWithEntity(anyLong(), any(), anyLong()))
                .thenAnswer(invocation -> CalendarEntityType.LOANS.getValue().longValue() == (Long) invocation.getArgument(2));
        when(calendarInstanceRepository.save(any(CalendarInstance.class))).thenAnswer(invocation -> {
            storedCalendarInstance = invocation.getArgument(0);
            return storedCalendarInstance;
        });
        doAnswer(invocation -> {
            storedCalendarInstance = null;
            return null;
        }).when(calendarInstanceRepository).delete(any(CalendarInstance.class));
        when(calendarRepository.save(any(Calendar.class))).thenAnswer(invocation -> invocation.getArgument(0));

        when(loanUtilService.buildScheduleGeneratorDTO(eq(loan), isNull())).thenAnswer(invocation -> {
            calendarsSeenByScheduleBuilder
                    .add(storedCalendarInstance == null ? NONE : storedCalendarInstance.getCalendar().getRecurrence());
            return mock(ScheduleGeneratorDTO.class);
        });
        doAnswer(invocation -> calendarsOfRegeneratedSchedules.add(calendarsSeenByScheduleBuilder.getLast())).when(loanScheduleService)
                .regenerateRepaymentSchedule(eq(loan), any(ScheduleGeneratorDTO.class));
    }

    @Test
    @WithTenantContext(tenantTimeZoneId = "Asia/Dubai")
    void fixedDayToSecondTuesdayRegeneratesTheScheduleOnSecondTuesdays() {
        modify(SECOND, TUESDAY);

        assertThat(dueDatesOfLastSchedule()).containsExactly(LocalDate.of(2026, 12, 8), LocalDate.of(2027, 1, 12), LocalDate.of(2027, 2, 9),
                LocalDate.of(2027, 3, 9), LocalDate.of(2027, 4, 13), LocalDate.of(2027, 5, 11), LocalDate.of(2027, 6, 8),
                LocalDate.of(2027, 7, 13), LocalDate.of(2027, 8, 10), LocalDate.of(2027, 9, 14), LocalDate.of(2027, 10, 12),
                LocalDate.of(2027, 11, 9));
        assertThat(calendarsOfRegeneratedSchedules.getLast()).isEqualTo(recurrence(SECOND, TUESDAY));
    }

    @Test
    @WithTenantContext(tenantTimeZoneId = "Asia/Dubai")
    void secondTuesdayToThirdFridayRegeneratesTheScheduleOnThirdFridays() {
        storedCalendarInstance = loanCalendarInstance(SECOND, TUESDAY);

        modify(THIRD, FRIDAY);

        assertThat(calendarsOfRegeneratedSchedules.getLast()).isEqualTo(recurrence(THIRD, FRIDAY));
        assertThat(dueDatesOfLastSchedule()).hasSize(12).allSatisfy(dueDate -> {
            assertThat(dueDate.getDayOfWeek()).isEqualTo(DayOfWeek.FRIDAY);
            assertThat(dueDate.getDayOfMonth()).isBetween(15, 21);
        });
    }

    @Test
    @WithTenantContext(tenantTimeZoneId = "Asia/Dubai")
    void secondTuesdayToFixedDayRegeneratesTheScheduleOnTheDisbursementDayOfMonth() {
        storedCalendarInstance = loanCalendarInstance(SECOND, TUESDAY);

        modify(null, null);

        assertThat(calendarsOfRegeneratedSchedules.getLast()).isEqualTo(NONE);
        assertThat(dueDatesOfLastSchedule()).hasSize(12).allSatisfy(dueDate -> assertThat(dueDate.getDayOfMonth()).isEqualTo(18));
    }

    @Test
    @WithTenantContext(tenantTimeZoneId = "Asia/Dubai")
    void unchangedNthDayDoesNotRegenerateTheScheduleAgain() {
        storedCalendarInstance = loanCalendarInstance(SECOND, TUESDAY);

        modify(SECOND, TUESDAY);

        verify(loanScheduleService, times(1)).regenerateRepaymentSchedule(eq(loan), any(ScheduleGeneratorDTO.class));
        assertThat(calendarsOfRegeneratedSchedules).containsExactly(recurrence(SECOND, TUESDAY));
    }

    private void modify(final Integer nthDay, final Integer dayOfWeek) {
        final Map<String, Object> changes = new HashMap<>();
        changes.put("repaymentFrequencyNthDayType", nthDay);
        changes.put("repaymentFrequencyDayOfWeekType", dayOfWeek);
        when(loanAssembler.updateFrom(command, loan)).thenAnswer(invocation -> {
            loanScheduleService.regenerateRepaymentSchedule(loan, loanUtilService.buildScheduleGeneratorDTO(loan, null));
            return changes;
        });

        underTest.modifyApplication(LOAN_ID, command);
    }

    private List<LocalDate> dueDatesOfLastSchedule() {
        final String recurrence = calendarsOfRegeneratedSchedules.getLast();
        final List<LocalDate> dueDates = new ArrayList<>();
        if (NONE.equals(recurrence)) {
            final DefaultScheduledDateGenerator dateGenerator = new DefaultScheduledDateGenerator();
            LocalDate dueDate = DISBURSEMENT;
            for (int period = 0; period < 12; period++) {
                dueDate = dateGenerator.getRepaymentPeriodDate(PeriodFrequencyType.MONTHS, 1, dueDate);
                dueDates.add(dueDate);
            }
            return dueDates;
        }
        final Calendar calendar = Calendar.createRepeatingCalendar("loan_schedule_" + LOAN_ID, DISBURSEMENT,
                CalendarType.COLLECTION.getValue(), recurrence);
        LocalDate dueDate = CalendarUtils.getFirstRepaymentMeetingDate(calendar, DISBURSEMENT, 1, "MONTHLY", false, 0);
        dueDates.add(dueDate);
        for (int period = 1; period < 12; period++) {
            dueDate = CalendarUtils.getNextRepaymentMeetingDate(recurrence, DISBURSEMENT, dueDate, 1, "MONTHLY", false, 0);
            dueDates.add(dueDate);
        }
        return dueDates;
    }

    private static CalendarInstance loanCalendarInstance(final int nthDay, final int dayOfWeek) {
        final Calendar calendar = Calendar.createRepeatingCalendar("loan_schedule_" + LOAN_ID, DISBURSEMENT,
                CalendarType.COLLECTION.getValue(), CalendarFrequencyType.MONTHLY, 1, dayOfWeek, nthDay);
        return new CalendarInstance(calendar, LOAN_ID, CalendarEntityType.LOANS.getValue());
    }

    private static String recurrence(final int nthDay, final int dayOfWeek) {
        return Calendar.createRepeatingCalendar("loan_schedule_" + LOAN_ID, DISBURSEMENT, CalendarType.COLLECTION.getValue(),
                CalendarFrequencyType.MONTHLY, 1, dayOfWeek, nthDay).getRecurrence();
    }
}
