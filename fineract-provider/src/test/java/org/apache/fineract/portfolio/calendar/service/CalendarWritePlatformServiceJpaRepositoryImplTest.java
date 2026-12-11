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
package org.apache.fineract.portfolio.calendar.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.calendar.data.CalendarCreateRequest;
import org.apache.fineract.portfolio.calendar.data.CalendarDeleteRequest;
import org.apache.fineract.portfolio.calendar.data.CalendarUpdateRequest;
import org.apache.fineract.portfolio.calendar.data.CalendarUpdateResponse;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.fineract.portfolio.calendar.domain.CalendarFrequencyType;
import org.apache.fineract.portfolio.calendar.domain.CalendarHistoryRepository;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstance;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstanceRepository;
import org.apache.fineract.portfolio.calendar.domain.CalendarRepository;
import org.apache.fineract.portfolio.calendar.exception.CalendarDateException;
import org.apache.fineract.portfolio.calendar.exception.CalendarDeleteNotAllowedException;
import org.apache.fineract.portfolio.calendar.exception.CalendarEntityTypeNotSupportedException;
import org.apache.fineract.portfolio.calendar.exception.CalendarNotFoundException;
import org.apache.fineract.portfolio.calendar.exception.CalendarParameterUpdateNotSupportedException;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.group.domain.Group;
import org.apache.fineract.portfolio.group.domain.GroupRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.loanaccount.service.LoanWritePlatformService;
import org.apache.fineract.portfolio.meeting.domain.MeetingRepository;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class CalendarWritePlatformServiceJpaRepositoryImplTest {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final Long GROUP_ID = 7L;
    private static final Long CALENDAR_ID = 11L;

    private CalendarRepository calendarRepository;
    private CalendarInstanceRepository calendarInstanceRepository;
    private GroupRepositoryWrapper groupRepository;
    private MeetingRepository meetingRepository;
    private CalendarWritePlatformServiceJpaRepositoryImpl service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(Map.of(BusinessDateType.BUSINESS_DATE, DateUtils.getLocalDateOfTenant()));
        calendarRepository = mock(CalendarRepository.class);
        calendarInstanceRepository = mock(CalendarInstanceRepository.class);
        groupRepository = mock(GroupRepositoryWrapper.class);
        meetingRepository = mock(MeetingRepository.class);
        final ConfigurationDomainService configurationDomainService = mock(ConfigurationDomainService.class);
        service = new CalendarWritePlatformServiceJpaRepositoryImpl(calendarRepository, mock(CalendarHistoryRepository.class),
                calendarInstanceRepository, mock(LoanWritePlatformService.class), configurationDomainService, groupRepository,
                mock(LoanRepositoryWrapper.class), mock(ClientRepositoryWrapper.class), meetingRepository);

        final Group group = mock(Group.class);
        when(group.getId()).thenReturn(GROUP_ID);
        when(group.getActivationDate()).thenReturn(LocalDate.of(2024, 1, 1));
        when(group.isGroup()).thenReturn(true);
        when(groupRepository.findOneWithNotFoundDetection(anyLong())).thenReturn(group);
        when(calendarRepository.saveAndFlush(any(Calendar.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(calendarInstanceRepository.countOfLoansSyncedWithCalendar(any(), any())).thenReturn(0);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void createKeepsEveryFieldOfARepeatingCalendar() {
        service.createCalendar(createRequest().description("Weekly collection").location("Village hall").endDate("31 December 2024")
                .duration(60).repeating(true).frequency(CalendarFrequencyType.WEEKLY.getValue()).interval(2).repeatsOnDay(1).remindById(1)
                .firstReminder(10).secondReminder(5).meetingtime("10:30").timeFormat("HH:mm").build());

        final Calendar calendar = savedCalendar();
        assertThat(calendar.getTitle()).isEqualTo("Collection meeting");
        assertThat(calendar.getDescription()).isEqualTo("Weekly collection");
        assertThat(calendar.getLocation()).isEqualTo("Village hall");
        assertThat(calendar.getStartDate()).isEqualTo(LocalDate.of(2024, 3, 4));
        assertThat(calendar.getEndDate()).isEqualTo(LocalDate.of(2024, 12, 31));
        assertThat(calendar.getDuration()).isEqualTo(60);
        assertThat(calendar.getTypeId()).isEqualTo(1);
        assertThat(calendar.isRepeating()).isTrue();
        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO");
        assertThat(calendar.getRemindById()).isEqualTo(1);
        assertThat(calendar.getFirstReminder()).isEqualTo(10);
        assertThat(calendar.getSecondReminder()).isEqualTo(5);
        assertThat(calendar.getMeetingTime()).isEqualTo(LocalTime.of(10, 30));
    }

    @Test
    void createBuildsAMonthlyOnDayRecurrence() {
        service.createCalendar(createRequest().repeating(true).frequency(CalendarFrequencyType.MONTHLY.getValue())
                .repeatsOnNthDayOfMonth(-2).repeatsOnDayOfMonth(15).build());

        assertThat(savedCalendar().getRecurrence()).isEqualTo("FREQ=MONTHLY;BYMONTHDAY=15");
    }

    @Test
    void createWithoutRepeatingStoresNoRecurrence() {
        service.createCalendar(createRequest().typeId(4).frequency(CalendarFrequencyType.WEEKLY.getValue()).repeatsOnDay(1).build());

        final Calendar calendar = savedCalendar();
        assertThat(calendar.isRepeating()).isFalse();
        assertThat(calendar.getRecurrence()).isNull();
    }

    @Test
    void createRejectsARepeatingCalendarWithoutFrequency() {
        assertValidationError(() -> service.createCalendar(createRequest().repeating(true).build()), "frequency");
    }

    @Test
    void createRejectsAWeeklyCalendarWithoutRepeatsOnDay() {
        assertValidationError(
                () -> service.createCalendar(createRequest().repeating(true).frequency(CalendarFrequencyType.WEEKLY.getValue()).build()),
                "repeatsOnDay");
    }

    @Test
    void createRejectsAStartDateWithoutDateFormat() {
        assertValidationError(() -> service.createCalendar(createRequest().dateFormat(null).build()), "startDate");
    }

    @Test
    void createRejectsAStartDateThatDoesNotMatchTheDateFormat() {
        assertValidationError(() -> service.createCalendar(createRequest().startDate("2024-03-04").build()), "startDate");
    }

    @Test
    void createRejectsAMeetingTimeWithoutTimeFormat() {
        assertValidationError(() -> service.createCalendar(weeklyCreateRequest().meetingtime("10:30").build()), "meetingtime");
    }

    @Test
    void createRejectsAnUnknownEntityType() {
        assertThatThrownBy(() -> service.createCalendar(weeklyCreateRequest().entityType("staff").build()))
                .isInstanceOf(CalendarEntityTypeNotSupportedException.class);
    }

    @Test
    void updateWithOnlyIntervalKeepsTheStoredDay() {
        final Calendar calendar = storedWeeklyCalendar();

        final CalendarUpdateResponse response = service.updateCalendar(updateRequest().interval(3).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=WEEKLY;INTERVAL=3;BYDAY=MO");
        assertThat(response.getChanges()).containsEntry("recurrence", "FREQ=WEEKLY;INTERVAL=3;BYDAY=MO");
    }

    @Test
    void updateWithOnlyRepeatsOnDayKeepsTheStoredInterval() {
        final Calendar calendar = storedWeeklyCalendar();

        service.updateCalendar(updateRequest().repeatsOnDay(3).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=WEEKLY;INTERVAL=2;BYDAY=WE");
    }

    @Test
    void updateOfTheTitleLeavesTheRecurrenceAlone() {
        final Calendar calendar = storedWeeklyCalendar();

        final CalendarUpdateResponse response = service.updateCalendar(updateRequest().title("Renamed").build());

        assertThat(calendar.getTitle()).isEqualTo("Renamed");
        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO");
        assertThat(response.getChanges()).containsOnlyKeys("title");
    }

    @Test
    void updateWithAnEmptyDescriptionOrLocationClearsIt() {
        final Calendar calendar = new Calendar("Meeting", "Old description", "Old location", LocalDate.of(2024, 3, 4), null, null, 4, false,
                null, null, null, null, null);
        when(calendarRepository.findById(CALENDAR_ID)).thenReturn(Optional.of(calendar));

        service.updateCalendar(updateRequest().description("").build());
        assertThat(calendar.getDescription()).isNull();
        assertThat(calendar.getLocation()).isEqualTo("Old location");

        service.updateCalendar(updateRequest().location("").build());
        assertThat(calendar.getLocation()).isNull();
    }

    @Test
    void updateRejectsAnIntervalChangeWhileLoansAreSynced() {
        storedWeeklyCalendar();
        when(calendarInstanceRepository.countOfLoansSyncedWithCalendar(any(), any())).thenReturn(1);

        assertThatThrownBy(() -> service.updateCalendar(updateRequest().interval(3).build()))
                .isInstanceOf(CalendarParameterUpdateNotSupportedException.class);
    }

    @Test
    void updateRejectsABlankTitle() {
        storedWeeklyCalendar();

        assertValidationError(() -> service.updateCalendar(updateRequest().title(" ").build()), "title");
    }

    @Test
    void updateRejectsARescheduleWithoutMeetingDates() {
        storedWeeklyCalendar();

        assertValidationError(() -> service.updateCalendar(updateRequest().reschedulebasedOnMeetingDates(true).build()),
                "presentMeetingDate");
    }

    @Test
    void updateRejectsTurningOnRepeatingWithoutFrequency() {
        final Calendar calendar = new Calendar("Meeting", null, null, LocalDate.of(2024, 3, 4), null, null, 4, false, null, null, null,
                null, null);
        when(calendarRepository.findById(CALENDAR_ID)).thenReturn(Optional.of(calendar));

        assertValidationError(() -> service.updateCalendar(updateRequest().repeating(true).build()), "frequency");
    }

    @Test
    void updateWithOnlyTheNthDayKeepsTheStoredWeekday() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(3).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYSETPOS=3;BYDAY=TU");
    }

    @Test
    void updateWithOnlyTheMonthlyWeekdayKeepsTheStoredNthDay() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        service.updateCalendar(updateRequest().repeatsOnLastWeekdayOfMonth(4).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TH");
    }

    @Test
    void updateWithOnlyIntervalKeepsTheStoredMonthlyDay() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        service.updateCalendar(updateRequest().interval(2).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;INTERVAL=2;BYSETPOS=2;BYDAY=TU");
    }

    @Test
    void updateWithOnlyTheDayOfMonthKeepsMeetingOnADay() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        service.updateCalendar(updateRequest().repeatsOnDayOfMonth(20).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYMONTHDAY=20");
    }

    @Test
    void updateOfTheLastDayOfTheMonthToALastWeekday() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYMONTHDAY=-1");

        service.updateCalendar(updateRequest().repeatsOnLastWeekdayOfMonth(5).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYSETPOS=-1;BYDAY=FR");
    }

    @Test
    void updateToTheLastWithoutAWeekdayMeansTheLastDayOfTheMonth() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(-1).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYMONTHDAY=-1");
    }

    @Test
    void updateToTheLastWithAWeekdayMeansTheLastWeekday() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(-1).repeatsOnLastWeekdayOfMonth(2).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYSETPOS=-1;BYDAY=TU");
    }

    // ------------------------------------------------------------- the monthly day of the merged recurrence

    @Test
    void updateRejectsAnNthDayWithoutAWeekday() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        assertMonthlyDayRejection(updateRequest().repeatsOnNthDayOfMonth(2),
                tuple("repeatsOnLastWeekdayOfMonth",
                        "validation.msg.calendar.repeatsOnLastWeekdayOfMonth.must.be.provided.when.repeatsOnNthDayOfMonth.is.second",
                        "The parameter `repeatsOnLastWeekdayOfMonth` must be provided when `repeatsOnNthDayOfMonth` is second"));
        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYMONTHDAY=15");
    }

    @Test
    void updateRejectsMeetingOnADayWithoutTheDay() {
        storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        assertMonthlyDayRejection(updateRequest().repeatsOnNthDayOfMonth(-2), tuple("repeatsOnDayOfMonth",
                "validation.msg.calendar.repeatsOnDayOfMonth.cannot.be.blank", "The parameter `repeatsOnDayOfMonth` is mandatory."));
    }

    @Test
    void updateReportsEveryMonthlyDayErrorInOrder() {
        // repeating is not sent, so only the check of the merged recurrence looks at these values
        storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        assertThatThrownBy(() -> service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(7).repeatsOnLastWeekdayOfMonth(9).build()))
                .isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                        e -> assertThat(e.getErrors()).extracting(ApiParameterError::getUserMessageGlobalisationCode).containsExactly(
                                "validation.msg.calendar.repeatsOnNthDayOfMonth.is.not.one.of.expected.enumerations",
                                "validation.msg.calendar.repeatsOnLastWeekdayOfMonth.is.not.within.expected.range"));
        assertThatThrownBy(() -> service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(-2).repeatsOnLastWeekdayOfMonth(9).build()))
                .isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                        e -> assertThat(e.getErrors()).extracting(ApiParameterError::getUserMessageGlobalisationCode).containsExactly(
                                "validation.msg.calendar.repeatsOnLastWeekdayOfMonth.is.not.within.expected.range",
                                "validation.msg.calendar.repeatsOnDayOfMonth.cannot.be.blank"));
    }

    @Test
    void updateChecksTheMonthlyDayWhenTheFrequencyChangesToMonthly() {
        storedWeeklyCalendar();

        assertValidationError(
                () -> service.updateCalendar(
                        updateRequest().frequency(CalendarFrequencyType.MONTHLY.getValue()).repeatsOnNthDayOfMonth(2).build()),
                "repeatsOnLastWeekdayOfMonth");
    }

    @Test
    void updateChecksTheMonthlyDayWhenRepeatingIsTurnedOn() {
        existingCalendar();

        assertValidationError(() -> service.updateCalendar(
                updateRequest().repeating(true).frequency(CalendarFrequencyType.MONTHLY.getValue()).repeatsOnNthDayOfMonth(-2).build()),
                "repeatsOnDayOfMonth");
    }

    @Test
    void updateDoesNotCheckTheMonthlyDayWhenNoRecurrenceFieldIsSent() {
        // the stored rule names an nth day without a weekday
        storedCalendar("FREQ=MONTHLY;BYSETPOS=2");

        service.updateCalendar(updateRequest().title("Renamed").build());

        verify(calendarRepository).saveAndFlush(any(Calendar.class));
    }

    @Test
    void updateDoesNotCheckTheMonthlyDayOfACalendarThatDoesNotRepeat() {
        existingCalendar();

        service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(2).build());

        verify(calendarRepository, never()).saveAndFlush(any(Calendar.class));
    }

    @Test
    void updateOfTheMeetingDatesDoesNotCheckTheMonthlyDay() {
        storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        service.updateCalendar(updateRequest().reschedulebasedOnMeetingDates(true).newMeetingDate("01 January 2100")
                .presentMeetingDate("04 March 2024").repeatsOnNthDayOfMonth(2).build());

        verify(calendarRepository).saveAndFlush(any(Calendar.class));
    }

    @Test
    void updateReportsAStartDateInThePastBeforeTheMonthlyDayError() {
        storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        assertThatThrownBy(() -> service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(2).startDate("04 March 2020").build()))
                .isInstanceOf(CalendarDateException.class);
    }

    @Test
    void updateReportsAChangeOfTheCalendarTypeBeforeTheMonthlyDayError() {
        storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        assertThatThrownBy(() -> service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(2).typeId(4).build()))
                .isInstanceOf(CalendarParameterUpdateNotSupportedException.class);
    }

    @Test
    void updateReportsTheMonthlyDayErrorBeforeTheFrequencyOfSyncedLoans() {
        storedWeeklyCalendar();
        when(calendarInstanceRepository.countOfLoansSyncedWithCalendar(any(), any())).thenReturn(1);

        assertValidationError(
                () -> service.updateCalendar(
                        updateRequest().frequency(CalendarFrequencyType.MONTHLY.getValue()).repeatsOnNthDayOfMonth(2).build()),
                "repeatsOnLastWeekdayOfMonth");
    }

    @Test
    void updateListsTheChangesInFieldOrder() {
        storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        final CalendarUpdateResponse response = service.updateCalendar(updateRequest().title("Renamed").description("New").location("Hall")
                .startDate("01 January 2100").endDate("31 December 2100").duration(30).repeatsOnDayOfMonth(20).remindById(1)
                .firstReminder(10).secondReminder(5).meetingtime("10:30").timeFormat("HH:mm").build());

        assertThat(response.getChanges().keySet()).containsExactly("title", "description", "location", "startDate", "dateFormat", "locale",
                "endDate", "duration", "recurrence", "remindById", "firstReminder", "secondReminder", "meetingtime");
    }

    private void assertMonthlyDayRejection(final CalendarUpdateRequest.CalendarUpdateRequestBuilder request, final Tuple expected) {
        assertThatThrownBy(() -> service.updateCalendar(request.build())).isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                e -> {
                    assertThat(e.getGlobalisationMessageCode()).isEqualTo("validation.msg.validation.errors.exist");
                    assertThat(e.getDefaultUserMessage()).isEqualTo("Validation errors exist.");
                    assertThat(e.getErrors()).extracting(ApiParameterError::getParameterName,
                            ApiParameterError::getUserMessageGlobalisationCode, ApiParameterError::getDefaultUserMessage)
                            .containsExactly(expected);
                });
        verify(calendarRepository, never()).saveAndFlush(any(Calendar.class));
    }

    // ------------------------------------------------------------- merging the recurrence

    @Test
    void updateTurningOnRepeatingStoresTheRecurrence() {
        final Calendar calendar = existingCalendar();

        final CalendarUpdateResponse response = service
                .updateCalendar(updateRequest().repeating(true).frequency(CalendarFrequencyType.WEEKLY.getValue()).repeatsOnDay(1).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=WEEKLY;BYDAY=MO");
        assertThat(response.getChanges().keySet()).containsExactly("repeating", "recurrence");
    }

    @ParameterizedTest
    @CsvSource({ "1, FREQ=DAILY;INTERVAL=2", "4, FREQ=YEARLY;INTERVAL=2" })
    void updateToADailyOrYearlyFrequencyKeepsOnlyTheInterval(final Integer frequency, final String recurrence) {
        final Calendar calendar = storedWeeklyCalendar();

        service.updateCalendar(updateRequest().frequency(frequency).build());

        assertThat(calendar.getRecurrence()).isEqualTo(recurrence);
    }

    @Test
    void updateOfTheFrequencyDoesNotCarryOverTheStoredDay() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        service.updateCalendar(updateRequest().frequency(CalendarFrequencyType.WEEKLY.getValue()).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=WEEKLY");
    }

    @Test
    void updateFromADayOfTheMonthToAnNthWeekday() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYMONTHDAY=15");

        service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(2).repeatsOnLastWeekdayOfMonth(2).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");
    }

    @Test
    void updateFromAnNthWeekdayToADayOfTheMonth() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY;BYSETPOS=2;BYDAY=TU");

        service.updateCalendar(updateRequest().repeatsOnNthDayOfMonth(-2).repeatsOnDayOfMonth(10).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;BYMONTHDAY=10");
    }

    @Test
    void updateOfTheIntervalOfAMonthlyRuleWithoutADay() {
        final Calendar calendar = storedCalendar("FREQ=MONTHLY");

        service.updateCalendar(updateRequest().interval(2).build());

        assertThat(calendar.getRecurrence()).isEqualTo("FREQ=MONTHLY;INTERVAL=2");
    }

    @Test
    void updateRejectsAFrequencyChangeWhileLoansAreSynced() {
        storedWeeklyCalendar();
        when(calendarInstanceRepository.countOfLoansSyncedWithCalendar(any(), any())).thenReturn(1);

        assertThatThrownBy(() -> service.updateCalendar(updateRequest().frequency(CalendarFrequencyType.DAILY.getValue()).build()))
                .isInstanceOfSatisfying(CalendarParameterUpdateNotSupportedException.class, e -> assertThat(e.getGlobalisationMessageCode())
                        .isEqualTo("error.msg.calendar.update.of.meeting.frequency.is.not.supported"));
    }

    private Calendar storedCalendar(final String recurrence) {
        final Calendar calendar = Calendar.createRepeatingCalendar("Meeting", LocalDate.of(2024, 3, 4), 1, recurrence);
        when(calendarRepository.findById(CALENDAR_ID)).thenReturn(Optional.of(calendar));
        return calendar;
    }

    private Calendar storedWeeklyCalendar() {
        final Calendar calendar = Calendar.createRepeatingCalendar("Meeting", LocalDate.of(2024, 3, 4), 1, CalendarFrequencyType.WEEKLY, 2,
                1, null);
        when(calendarRepository.findById(CALENDAR_ID)).thenReturn(Optional.of(calendar));
        return calendar;
    }

    // ------------------------------------------------------------- a collection calendar must repeat

    @Test
    void createRejectsACollectionCalendarThatDoesNotRepeat() {
        assertMustRepeatRejection(() -> service.createCalendar(createRequest().build()));

        verify(calendarRepository, never()).saveAndFlush(any(Calendar.class));
    }

    @Test
    void createReportsACollectionCalendarThatDoesNotRepeatAloneAndBeforeTheStartDateError() {
        // the start date is before the activation date of the group, which is reported when there is no other error
        assertMustRepeatRejection(() -> service.createCalendar(createRequest().startDate("04 March 2023").build()));
    }

    @Test
    void createReportsTheStartDateErrorForACalendarThatMayNotRepeat() {
        assertThatThrownBy(() -> service.createCalendar(createRequest().typeId(4).startDate("04 March 2023").build()))
                .isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                        e -> assertThat(e.getErrors()).extracting(ApiParameterError::getUserMessageGlobalisationCode)
                                .containsExactly("validation.msg.calendar.cannot.be.before.groups.activation.date"));
    }

    @Test
    void updateRejectsTurningOffRepeatingOfACollectionCalendar() {
        storedWeeklyCalendar();

        assertMustRepeatRejection(() -> service.updateCalendar(updateRequest().repeating(false).build()));

        verify(calendarRepository, never()).saveAndFlush(any(Calendar.class));
    }

    @Test
    void updateRejectsACollectionCalendarThatIsStoredAsNotRepeatingEvenWhenRepeatingIsNotSent() {
        final Calendar calendar = storedWeeklyCalendar();
        ReflectionTestUtils.setField(calendar, "repeating", false);

        assertMustRepeatRejection(() -> service.updateCalendar(updateRequest().title("New title").build()));

        verify(calendarRepository, never()).saveAndFlush(any(Calendar.class));
    }

    @Test
    void updateAcceptsTurningOffRepeatingOfACalendarThatMayNotRepeat() {
        final Calendar calendar = new Calendar("Meeting", null, null, LocalDate.of(2024, 3, 4), null, null, 4, true,
                "FREQ=WEEKLY;INTERVAL=1;BYDAY=MO", null, null, null, null);
        when(calendarRepository.findById(CALENDAR_ID)).thenReturn(Optional.of(calendar));

        service.updateCalendar(updateRequest().repeating(false).build());

        assertThat(calendar.isRepeating()).isFalse();
        assertThat(calendar.getRecurrence()).isNull();
    }

    @Test
    void updateReportsAStartDateInThePastBeforeTheCollectionCalendarError() {
        storedWeeklyCalendar();

        assertThatThrownBy(() -> service.updateCalendar(updateRequest().repeating(false).startDate("04 March 2020").build()))
                .isInstanceOfSatisfying(CalendarDateException.class,
                        e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.calendar.new.start.date.cannot.be.in.past"));
    }

    @Test
    void updateReportsAChangeOfTheCalendarTypeBeforeTheCollectionCalendarError() {
        storedWeeklyCalendar();

        assertThatThrownBy(() -> service.updateCalendar(updateRequest().repeating(false).typeId(4).build())).isInstanceOfSatisfying(
                CalendarParameterUpdateNotSupportedException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.calendar.update.of.meeting.type.is.not.supported"));
    }

    @Test
    void updateOfTheMeetingDatesDoesNotCheckTheRepeatingFlag() {
        final Calendar calendar = storedWeeklyCalendar();

        service.updateCalendar(updateRequest().reschedulebasedOnMeetingDates(true).newMeetingDate("01 January 2100")
                .presentMeetingDate("04 March 2024").repeating(false).build());

        assertThat(calendar.isRepeating()).isTrue();
        assertThat(calendar.getStartDate()).isEqualTo(LocalDate.of(2100, 1, 1));
    }

    private static void assertMustRepeatRejection(final Runnable call) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(PlatformApiDataValidationException.class, e -> {
            assertThat(e.getGlobalisationMessageCode()).isEqualTo("validation.msg.validation.errors.exist");
            assertThat(e.getErrors()).hasSize(1);
            final ApiParameterError error = e.getErrors().get(0);
            assertThat(error.getUserMessageGlobalisationCode()).isEqualTo("validation.msg.calendar.must.repeat.for.collection.calendar");
            assertThat(error.getDefaultUserMessage()).isEqualTo("Failed data validation due to: must.repeat.for.collection.calendar.");
            assertThat(error.getParameterName()).isEqualTo("repeating");
        });
    }

    @Test
    void deleteRemovesCalendarInstancesAndCalendar() {
        final Calendar calendar = existingCalendar();
        final List<CalendarInstance> instances = List.of(instance(21L, calendar, CalendarEntityType.GROUPS),
                instance(22L, calendar, CalendarEntityType.CENTERS));
        when(calendarInstanceRepository.findByCalendarId(CALENDAR_ID)).thenReturn(instances);
        when(meetingRepository.existsByCalendarInstanceIdIn(List.of(21L, 22L))).thenReturn(false);

        assertThat(service.deleteCalendar(deleteRequest()).getResourceId()).isEqualTo(CALENDAR_ID);

        verify(calendarInstanceRepository).deleteAll(instances);
        verify(calendarRepository).delete(calendar);
    }

    @Test
    void deleteRejectsCalendarLinkedToLoan() {
        final Calendar calendar = existingCalendar();
        final List<CalendarInstance> instances = List.of(instance(21L, calendar, CalendarEntityType.GROUPS),
                instance(23L, calendar, CalendarEntityType.LOANS));
        when(calendarInstanceRepository.findByCalendarId(CALENDAR_ID)).thenReturn(instances);

        assertThatThrownBy(() -> service.deleteCalendar(deleteRequest())).isInstanceOfSatisfying(CalendarDeleteNotAllowedException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.calendar.delete.not.allowed.linked.to.account"));
        verify(calendarRepository, never()).delete(any(Calendar.class));
    }

    @Test
    void deleteRejectsCalendarWithMeetings() {
        final Calendar calendar = existingCalendar();
        final List<CalendarInstance> instances = List.of(instance(21L, calendar, CalendarEntityType.GROUPS));
        when(calendarInstanceRepository.findByCalendarId(CALENDAR_ID)).thenReturn(instances);
        when(meetingRepository.existsByCalendarInstanceIdIn(List.of(21L))).thenReturn(true);

        assertThatThrownBy(() -> service.deleteCalendar(deleteRequest())).isInstanceOfSatisfying(CalendarDeleteNotAllowedException.class,
                e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.calendar.delete.not.allowed.has.meetings"));
        verify(calendarRepository, never()).delete(any(Calendar.class));
    }

    @Test
    void deleteOfUnknownCalendarFailsWithNotFound() {
        when(calendarRepository.findById(CALENDAR_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteCalendar(deleteRequest())).isInstanceOf(CalendarNotFoundException.class);
    }

    private Calendar existingCalendar() {
        final Calendar calendar = new Calendar("Meeting", null, null, LocalDate.of(2024, 3, 4), null, null, 4, false, null, null, null,
                null, null);
        when(calendarRepository.findById(CALENDAR_ID)).thenReturn(Optional.of(calendar));
        return calendar;
    }

    private static CalendarInstance instance(final Long id, final Calendar calendar, final CalendarEntityType entityType) {
        final CalendarInstance instance = spy(CalendarInstance.from(calendar, 5L, entityType.getValue()));
        doReturn(id).when(instance).getId();
        return instance;
    }

    private static CalendarDeleteRequest deleteRequest() {
        return CalendarDeleteRequest.builder().calendarId(CALENDAR_ID).build();
    }

    private Calendar savedCalendar() {
        final ArgumentCaptor<Calendar> captor = ArgumentCaptor.forClass(Calendar.class);
        verify(calendarRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private static CalendarCreateRequest.CalendarCreateRequestBuilder createRequest() {
        return CalendarCreateRequest.builder().entityType("groups").entityId(GROUP_ID).title("Collection meeting")
                .startDate("04 March 2024").typeId(1).dateFormat(DATE_FORMAT).locale("en");
    }

    private static CalendarCreateRequest.CalendarCreateRequestBuilder weeklyCreateRequest() {
        return createRequest().repeating(true).frequency(CalendarFrequencyType.WEEKLY.getValue()).repeatsOnDay(1);
    }

    private static CalendarUpdateRequest.CalendarUpdateRequestBuilder updateRequest() {
        return CalendarUpdateRequest.builder().entityType("clients").entityId(3L).calendarId(CALENDAR_ID).dateFormat(DATE_FORMAT)
                .locale("en");
    }

    private static void assertValidationError(final Runnable call, final String parameterName) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(PlatformApiDataValidationException.class,
                e -> assertThat(e.getErrors()).extracting(ApiParameterError::getParameterName).contains(parameterName));
    }
}
