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
package org.apache.fineract.portfolio.loanaccount.loanschedule.domain;

import java.math.MathContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import net.fortuna.ical4j.model.Recur;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.organisation.holiday.domain.Holiday;
import org.apache.fineract.organisation.holiday.service.HolidayUtil;
import org.apache.fineract.organisation.monetary.domain.Money;
import org.apache.fineract.organisation.workingdays.data.AdjustedDateDetailsDTO;
import org.apache.fineract.organisation.workingdays.domain.RepaymentRescheduleType;
import org.apache.fineract.organisation.workingdays.service.WorkingDaysUtil;
import org.apache.fineract.portfolio.calendar.data.CalendarHistoryDataWrapper;
import org.apache.fineract.portfolio.calendar.domain.Calendar;
import org.apache.fineract.portfolio.calendar.domain.CalendarHistory;
import org.apache.fineract.portfolio.calendar.domain.CalendarInstance;
import org.apache.fineract.portfolio.calendar.service.CalendarUtils;
import org.apache.fineract.portfolio.common.domain.MonthEndDueDateStrategy;
import org.apache.fineract.portfolio.common.domain.MonthlyDueDateResolver;
import org.apache.fineract.portfolio.common.domain.PeriodFrequencyType;
import org.apache.fineract.portfolio.loanaccount.data.HolidayDetailDTO;
import org.springframework.stereotype.Component;

@Component
public class DefaultScheduledDateGenerator implements ScheduledDateGenerator {

    @Override
    public LocalDate getNextRestScheduleDate(LocalDate startDate, LoanApplicationTerms loanApplicationTerms,
            HolidayDetailDTO holidayDetailDTO) {
        if (loanApplicationTerms.getRecalculationFrequencyType().isSameAsRepayment()) {
            return generateNextScheduleDateStartingFromDisburseDateOrRescheduleDate(startDate, loanApplicationTerms, holidayDetailDTO);
        }
        CalendarInstance calendarInstance = loanApplicationTerms.getRestCalendarInstance();
        return CalendarUtils.getNextScheduleDate(calendarInstance.getCalendar(), startDate);
    }

    @Override
    public LocalDate getPrepaymentInterestCalculationDate(LocalDate onDate, LoanApplicationTerms loanApplicationTerms,
            HolidayDetailDTO holidayDetailDTO) {
        if (loanApplicationTerms.getPreClosureInterestCalculationStrategy().calculateTillRestFrequencyEnabled()) {
            return getNextRestScheduleDate(onDate.minusDays(1), loanApplicationTerms, holidayDetailDTO);
        }
        return onDate;
    }

    @Override
    public List<LoanScheduleModelRepaymentPeriod> generateRepaymentPeriods(final MathContext mc, final LocalDate scheduleStartDate,
            final LoanApplicationTerms loanApplicationTerms, final HolidayDetailDTO holidayDetailDTO) {
        final Money zeroAmount = Money.zero(loanApplicationTerms.getCurrency(), mc);
        final int numberOfRepayments = loanApplicationTerms.getNumberOfRepayments();
        final ArrayList<LoanScheduleModelRepaymentPeriod> repaymentPeriods = new ArrayList<>(numberOfRepayments);
        // a fixed length loan matures on this date whatever the working days and holidays are
        final LocalDate fixedLengthMaturityDate = loanApplicationTerms.getFixedLength() != null
                ? loanApplicationTerms.calculateMaxDateForFixedLength()
                : null;
        LocalDate lastRepaymentDate = scheduleStartDate;
        LocalDate lastAdjustedRepaymentDate = scheduleStartDate;
        LocalDate nextRepaymentDate;
        boolean isFirstRepayment = true;
        for (int repaymentPeriodNumber = 1; repaymentPeriodNumber <= numberOfRepayments; repaymentPeriodNumber++) {
            nextRepaymentDate = generateNextRepaymentDate(lastRepaymentDate, loanApplicationTerms, isFirstRepayment);
            // skip due dates the previous adjusted due date has already passed; the first repayment date is kept as
            // given, like for cumulative loans, even when it falls on the schedule start date
            while (!isFirstRepayment && !nextRepaymentDate.isAfter(lastAdjustedRepaymentDate)) {
                nextRepaymentDate = generateNextRepaymentDate(nextRepaymentDate, loanApplicationTerms, false);
            }

            final LocalDate adjustedRepaymentDate;
            if (fixedLengthMaturityDate == null) {
                adjustedRepaymentDate = adjustRepaymentDate(nextRepaymentDate, loanApplicationTerms, holidayDetailDTO)
                        .getChangedScheduleDate();
            } else if (repaymentPeriodNumber == numberOfRepayments) {
                nextRepaymentDate = fixedLengthMaturityDate;
                adjustedRepaymentDate = fixedLengthMaturityDate;
            } else {
                final LocalDate followingRepaymentDate = repaymentPeriodNumber + 1 == numberOfRepayments ? fixedLengthMaturityDate
                        : generateNextRepaymentDate(nextRepaymentDate, loanApplicationTerms, false);
                adjustedRepaymentDate = adjustRepaymentDateBefore(nextRepaymentDate, followingRepaymentDate, loanApplicationTerms,
                        holidayDetailDTO);
            }
            repaymentPeriods.add(LoanScheduleModelRepaymentPeriod.repayment(repaymentPeriodNumber, lastAdjustedRepaymentDate,
                    adjustedRepaymentDate, zeroAmount, zeroAmount, zeroAmount, zeroAmount, zeroAmount, zeroAmount, false, mc));
            lastRepaymentDate = nextRepaymentDate;
            lastAdjustedRepaymentDate = adjustedRepaymentDate;
            isFirstRepayment = false;
        }
        return repaymentPeriods;
    }

    /**
     * Moves the due date off a non-working day or holiday only when the moved date is still before the following due
     * date, and otherwise keeps it where it is. On a fixed length loan this keeps every due date before the maturity
     * date.
     */
    private LocalDate adjustRepaymentDateBefore(final LocalDate repaymentDate, final LocalDate followingRepaymentDate,
            final LoanApplicationTerms loanApplicationTerms, final HolidayDetailDTO holidayDetailDTO) {
        final LocalDate adjustedRepaymentDate = adjustRepaymentDate(repaymentDate, loanApplicationTerms, holidayDetailDTO)
                .getChangedScheduleDate();
        return adjustedRepaymentDate.isBefore(followingRepaymentDate) ? adjustedRepaymentDate : repaymentDate;
    }

    @Override
    public LocalDate getLastRepaymentDate(final LoanApplicationTerms loanApplicationTerms, final HolidayDetailDTO holidayDetailDTO) {

        final int numberOfRepayments = loanApplicationTerms.getNumberOfRepayments();

        LocalDate lastRepaymentDate = loanApplicationTerms.getRepaymentStartDate();
        boolean isFirstRepayment = true;
        for (int repaymentPeriod = 1; repaymentPeriod <= numberOfRepayments; repaymentPeriod++) {
            lastRepaymentDate = generateNextRepaymentDate(lastRepaymentDate, loanApplicationTerms, isFirstRepayment);
            isFirstRepayment = false;
        }
        if (loanApplicationTerms.getFixedLength() != null
                && loanApplicationTerms.calculateMaxDateForFixedLength().compareTo(lastRepaymentDate) != 0) {
            lastRepaymentDate = loanApplicationTerms.calculateMaxDateForFixedLength();
        }
        lastRepaymentDate = adjustRepaymentDate(lastRepaymentDate, loanApplicationTerms, holidayDetailDTO).getChangedScheduleDate();
        return lastRepaymentDate;
    }

    @Override
    public LocalDate generateNextRepaymentDate(final LocalDate lastRepaymentDate, final LoanApplicationTerms loanApplicationTerms,
            boolean isFirstRepayment) {
        final LocalDate firstRepaymentPeriodDate = loanApplicationTerms.getCalculatedRepaymentsStartingFromLocalDate();
        LocalDate dueRepaymentPeriodDate = null;
        if (isFirstRepayment && firstRepaymentPeriodDate != null) {
            dueRepaymentPeriodDate = firstRepaymentPeriodDate;

        } else {
            LocalDate seedDate = null;
            String reccuringString = null;
            Calendar currentCalendar = loanApplicationTerms.getLoanCalendar();
            if (loanApplicationTerms.getRepaymentPeriodFrequencyType().isSemiMonthly()) {
                // The two due days are fixed points of the calendar month, so the next date is the first of them
                // after the previous one rather than an offset added to it.
                return SemiMonthlyScheduleDates.next(lastRepaymentDate, loanApplicationTerms.semiMonthlyDueDays());
            }
            // the meeting calendar decides a calendar loan's due dates, so the strategy must not steer even the date
            // the calendar history is looked up by
            final MonthEndDueDateStrategy monthEndDueDateStrategy = currentCalendar == null
                    ? loanApplicationTerms.getMonthEndDueDateStrategy()
                    : null;
            final LocalDate chainedFromDate = currentCalendar == null
                    ? LoanApplicationTerms.unrollChainedDueDate(loanApplicationTerms, lastRepaymentDate)
                    : lastRepaymentDate;
            dueRepaymentPeriodDate = getRepaymentPeriodDate(loanApplicationTerms.getRepaymentPeriodFrequencyType(),
                    loanApplicationTerms.getRepaymentEvery(), chainedFromDate);
            dueRepaymentPeriodDate = (LocalDate) MonthlyDueDateResolver.adjustDate(dueRepaymentPeriodDate,
                    loanApplicationTerms.getSeedDate(), loanApplicationTerms.getRepaymentPeriodFrequencyType(), monthEndDueDateStrategy);
            if (currentCalendar != null) {
                // If we have currentCalendar object, this means there is a
                // calendar associated with
                // the loan, and we should use it in order to calculate next
                // repayment

                CalendarHistory calendarHistory = null;
                CalendarHistoryDataWrapper calendarHistoryDataWrapper = loanApplicationTerms.getCalendarHistoryDataWrapper();
                if (calendarHistoryDataWrapper != null) {
                    calendarHistory = loanApplicationTerms.getCalendarHistoryDataWrapper().getCalendarHistory(dueRepaymentPeriodDate);
                }

                // get the start date from the calendar history
                if (calendarHistory == null) {
                    seedDate = currentCalendar.getStartDateLocalDate();
                    reccuringString = currentCalendar.getRecurrence();
                } else {
                    seedDate = calendarHistory.getStartDate();
                    reccuringString = calendarHistory.getRecurrence();
                }

                dueRepaymentPeriodDate = CalendarUtils.getNextRepaymentMeetingDate(reccuringString, seedDate, lastRepaymentDate,
                        loanApplicationTerms.getRepaymentEvery(),
                        CalendarUtils.getMeetingFrequencyFromPeriodFrequencyType(loanApplicationTerms.getLoanTermPeriodFrequencyType()),
                        loanApplicationTerms.isSkipRepaymentOnFirstDayofMonth(), loanApplicationTerms.getNumberOfdays());
            }
        }

        return dueRepaymentPeriodDate;
    }

    @Override
    public LocalDate generateNextRepaymentDate(LocalDate lastRepaymentDate, LoanApplicationTerms loanApplicationTerms,
            final boolean isFirstRepayment, final Integer periodNumber) {
        LocalDate dueRepaymentPeriodDate = generateNextRepaymentDate(lastRepaymentDate, loanApplicationTerms, isFirstRepayment);

        // Fixed Length validation only for Last Installment
        if (loanApplicationTerms.isLastPeriod(periodNumber)) {
            final LocalDate maxDateForFixedLength = loanApplicationTerms.calculateMaxDateForFixedLength();
            if (maxDateForFixedLength != null && dueRepaymentPeriodDate.compareTo(maxDateForFixedLength) != 0) {
                dueRepaymentPeriodDate = maxDateForFixedLength;
            }
        }

        return dueRepaymentPeriodDate;
    }

    @Override
    public AdjustedDateDetailsDTO adjustRepaymentDate(final LocalDate dueRepaymentPeriodDate,
            final LoanApplicationTerms loanApplicationTerms, final HolidayDetailDTO holidayDetailDTO) {
        final LocalDate adjustedDate = dueRepaymentPeriodDate;
        return getAdjustedDateDetailsDTO(dueRepaymentPeriodDate, loanApplicationTerms, holidayDetailDTO, adjustedDate);
    }

    private AdjustedDateDetailsDTO getAdjustedDateDetailsDTO(final LocalDate dueRepaymentPeriodDate,
            final LoanApplicationTerms loanApplicationTerms, final HolidayDetailDTO holidayDetailDTO, final LocalDate adjustedDate) {
        final boolean isFirstRepayment = false;
        final LocalDate nextRepaymentPeriodDueDate = generateNextRepaymentDate(adjustedDate, loanApplicationTerms, isFirstRepayment);
        final AdjustedDateDetailsDTO newAdjustedDateDetailsDTO = new AdjustedDateDetailsDTO(adjustedDate, dueRepaymentPeriodDate,
                nextRepaymentPeriodDueDate);
        return recursivelyCheckNonWorkingDaysAndHolidaysAndWorkingDaysExemptionToGenerateNextRepaymentPeriodDate(newAdjustedDateDetailsDTO,
                loanApplicationTerms, holidayDetailDTO, isFirstRepayment);
    }

    /**
     * Recursively checking non working days and holidays and working days exemption to generate next repayment period
     * date Base on the configuration
     *
     * @param adjustedDateDetailsDTO
     * @param loanApplicationTerms
     * @param holidayDetailDTO
     * @param isFirstRepayment
     * @return
     */
    private AdjustedDateDetailsDTO recursivelyCheckNonWorkingDaysAndHolidaysAndWorkingDaysExemptionToGenerateNextRepaymentPeriodDate(
            final AdjustedDateDetailsDTO adjustedDateDetailsDTO, final LoanApplicationTerms loanApplicationTerms,
            final HolidayDetailDTO holidayDetailDTO, final boolean isFirstRepayment) {
        if (holidayDetailDTO != null) {
            final Recur recur = CalendarUtils.getICalRecur(holidayDetailDTO.getWorkingDays().getRecurrence());
            final boolean isSevenDaysWeek = (recur.getDayList().size() == 7); // 7 Seven days in the week
            // If Workings days are not seven day week
            if (!isSevenDaysWeek) {
                checkAndUpdateWorkingDayIfRepaymentDateIsNonWorkingDay(adjustedDateDetailsDTO, holidayDetailDTO, loanApplicationTerms,
                        isFirstRepayment);
            }
            // Check Holidays If applied
            checkAndUpdateWorkingDayIfRepaymentDateIsHolidayDay(adjustedDateDetailsDTO, holidayDetailDTO, loanApplicationTerms,
                    isFirstRepayment);

            /**
             * Check Changed Schedule Date is holiday or is not a working day Then re-call this method to get the non
             * holiday and working day
             */
            if ((holidayDetailDTO.isHolidayEnabled() && HolidayUtil.getApplicableHoliday(adjustedDateDetailsDTO.getChangedScheduleDate(),
                    holidayDetailDTO.getHolidays()) != null)
                    || WorkingDaysUtil.isNonWorkingDay(holidayDetailDTO.getWorkingDays(),
                            adjustedDateDetailsDTO.getChangedScheduleDate())) {
                recursivelyCheckNonWorkingDaysAndHolidaysAndWorkingDaysExemptionToGenerateNextRepaymentPeriodDate(adjustedDateDetailsDTO,
                        loanApplicationTerms, holidayDetailDTO, isFirstRepayment);
            }
        }
        return adjustedDateDetailsDTO;
    }

    /**
     * This method to check and update the working day if repayment date is holiday
     *
     * @param adjustedDateDetailsDTO
     * @param holidayDetailDTO
     * @param loanApplicationTerms
     * @param isFirstRepayment
     */
    private void checkAndUpdateWorkingDayIfRepaymentDateIsHolidayDay(final AdjustedDateDetailsDTO adjustedDateDetailsDTO,
            final HolidayDetailDTO holidayDetailDTO, final LoanApplicationTerms loanApplicationTerms, final boolean isFirstRepayment) {
        if (holidayDetailDTO.isHolidayEnabled()) {
            Holiday applicableHolidayForNewAdjustedDate = null;
            while ((applicableHolidayForNewAdjustedDate = HolidayUtil.getApplicableHoliday(adjustedDateDetailsDTO.getChangedScheduleDate(),
                    holidayDetailDTO.getHolidays())) != null) {
                if (applicableHolidayForNewAdjustedDate.getReScheduleType().isResheduleToNextRepaymentDate()) {
                    LocalDate nextRepaymentPeriodDueDate = adjustedDateDetailsDTO.getChangedActualRepaymentDate();
                    while (!DateUtils.isAfter(nextRepaymentPeriodDueDate, adjustedDateDetailsDTO.getChangedScheduleDate())) {
                        nextRepaymentPeriodDueDate = generateNextRepaymentDate(nextRepaymentPeriodDueDate, loanApplicationTerms,
                                isFirstRepayment);
                    }
                    adjustedDateDetailsDTO.setChangedScheduleDate(nextRepaymentPeriodDueDate);
                    adjustedDateDetailsDTO.setNextRepaymentPeriodDueDate(nextRepaymentPeriodDueDate);
                    adjustedDateDetailsDTO.setChangedActualRepaymentDate(adjustedDateDetailsDTO.getChangedScheduleDate());
                } else {
                    HolidayUtil.updateRepaymentRescheduleDateToWorkingDayIfItIsHoliday(adjustedDateDetailsDTO,
                            applicableHolidayForNewAdjustedDate);
                }
            }
        }
    }

    /**
     * This method to check and update the working day if repayment date is non working day
     *
     * @param adjustedDateDetailsDTO
     * @param holidayDetailDTO
     * @param isFirstRepayment
     * @param loanApplicationTerms
     */
    private void checkAndUpdateWorkingDayIfRepaymentDateIsNonWorkingDay(final AdjustedDateDetailsDTO adjustedDateDetailsDTO,
            final HolidayDetailDTO holidayDetailDTO, final LoanApplicationTerms loanApplicationTerms, final boolean isFirstRepayment) {

        while (WorkingDaysUtil.isNonWorkingDay(holidayDetailDTO.getWorkingDays(), adjustedDateDetailsDTO.getChangedScheduleDate())) {
            final RepaymentRescheduleType repaymentRescheduleType = WorkingDaysUtil
                    .getRepaymentRescheduleType(holidayDetailDTO.getWorkingDays());

            if (repaymentRescheduleType.isMoveToNextRepaymentDay()) {
                LocalDate nextRepaymentPeriodDueDate = adjustedDateDetailsDTO.getNextRepaymentPeriodDueDate();
                while (WorkingDaysUtil.isNonWorkingDay(holidayDetailDTO.getWorkingDays(), nextRepaymentPeriodDueDate)
                        || DateUtils.isAfter(adjustedDateDetailsDTO.getChangedScheduleDate(), nextRepaymentPeriodDueDate)) {
                    nextRepaymentPeriodDueDate = generateNextRepaymentDate(nextRepaymentPeriodDueDate, loanApplicationTerms,
                            isFirstRepayment);
                }
                adjustedDateDetailsDTO.setNextRepaymentPeriodDueDate(nextRepaymentPeriodDueDate);
            }
            WorkingDaysUtil.updateWorkingDayIfRepaymentDateIsNonWorkingDay(adjustedDateDetailsDTO, holidayDetailDTO.getWorkingDays());
        }
    }

    @Override
    public LocalDate getRepaymentPeriodDate(final PeriodFrequencyType frequency, final int repaidEvery, final LocalDate startDate) {
        LocalDate dueRepaymentPeriodDate = startDate;
        switch (frequency) {
            case DAYS -> dueRepaymentPeriodDate = startDate.plusDays(repaidEvery);
            case WEEKS -> dueRepaymentPeriodDate = startDate.plusWeeks(repaidEvery);
            case MONTHS -> dueRepaymentPeriodDate = startDate.plusMonths(repaidEvery);
            case YEARS -> dueRepaymentPeriodDate = startDate.plusYears(repaidEvery);
            case SEMI_MONTHLY ->
                // A semi-monthly due date depends on the configured day of the month, which this method does not
                // receive. Callers must go through generateNextRepaymentDate, which has the loan terms at hand.
                throw new UnsupportedOperationException("A semi-monthly repayment date cannot be derived from a period length");
            case INVALID -> {
            }
            case WHOLE_TERM -> {
                // TODO: Implement getRepaymentPeriodDate for WHOLE_TERM
            }
        }
        return dueRepaymentPeriodDate;
    }

    /**
     * {@code startDate} moved on by {@code repaidEvery} periods, with a monthly date whose day is missing from the
     * target month placed by the strategy rather than always clamped.
     */
    @Override
    public LocalDate getRepaymentPeriodDate(final PeriodFrequencyType frequency, final int repaidEvery, final LocalDate startDate,
            final MonthEndDueDateStrategy monthEndDueDateStrategy) {
        if (frequency == PeriodFrequencyType.MONTHS) {
            return MonthlyDueDateResolver.plusMonths(startDate, repaidEvery, monthEndDueDateStrategy);
        }
        return getRepaymentPeriodDate(frequency, repaidEvery, startDate);
    }

    @Override
    public Boolean isDateFallsInSchedule(final PeriodFrequencyType frequency, final int repaidEvery, final LocalDate startDate,
            final LocalDate date) {
        boolean isScheduledDate = false;
        switch (frequency) {
            case DAYS -> {
                int diff = DateUtils.getExactDifferenceInDays(startDate, date);
                isScheduledDate = (diff % repaidEvery) == 0;
            }
            case WEEKS -> {
                int weekDiff = DateUtils.getExactDifference(startDate, date, ChronoUnit.WEEKS);
                isScheduledDate = (weekDiff % repaidEvery) == 0;
                if (isScheduledDate) {
                    LocalDate modifiedDate = startDate.plusWeeks(weekDiff);
                    isScheduledDate = DateUtils.isEqual(modifiedDate, date);
                }
            }
            case MONTHS -> {
                int monthDiff = DateUtils.getExactDifference(startDate, date, ChronoUnit.MONTHS);
                isScheduledDate = (monthDiff % repaidEvery) == 0;
                if (isScheduledDate) {
                    LocalDate modifiedDate = startDate.plusMonths(monthDiff);
                    isScheduledDate = DateUtils.isEqual(modifiedDate, date);
                }
            }
            case YEARS -> {
                int yearDiff = DateUtils.getExactDifference(startDate, date, ChronoUnit.YEARS);
                isScheduledDate = (yearDiff % repaidEvery) == 0;
                if (isScheduledDate) {
                    LocalDate modifiedDate = startDate.plusYears(yearDiff);
                    isScheduledDate = DateUtils.isEqual(modifiedDate, date);
                }
            }
            case INVALID, SEMI_MONTHLY -> {
                // This is only asked of a standing instruction recurrence, and SEMI_MONTHLY is not offered as one, so
                // no date falls in such a schedule.
            }
            case WHOLE_TERM -> {
                // TODO: Implement getRepaymentPeriodDate for WHOLE_TERM
            }
        }
        return isScheduledDate;
    }

    @Override
    public LocalDate idealDisbursementDateBasedOnFirstRepaymentDate(final PeriodFrequencyType repaymentPeriodFrequencyType,
            final int repaidEvery, final LocalDate firstRepaymentDate, final Calendar loanCalendar, final HolidayDetailDTO holidayDetailDTO,
            final LoanApplicationTerms loanApplicationTerms) {

        LocalDate idealDisbursementDate = null;

        switch (repaymentPeriodFrequencyType) {
            case DAYS -> idealDisbursementDate = firstRepaymentDate.minusDays(repaidEvery);
            case WEEKS -> idealDisbursementDate = firstRepaymentDate.minusWeeks(repaidEvery);
            case MONTHS -> {
                if (loanCalendar == null) {
                    idealDisbursementDate = idealDisbursementDateForMonthlyRepayments(repaidEvery, firstRepaymentDate,
                            loanApplicationTerms);
                } else {
                    idealDisbursementDate = CalendarUtils.getNewRepaymentMeetingDate(loanCalendar.getRecurrence(),
                            firstRepaymentDate.minusMonths(repaidEvery), firstRepaymentDate.minusMonths(repaidEvery), repaidEvery,
                            CalendarUtils.getMeetingFrequencyFromPeriodFrequencyType(repaymentPeriodFrequencyType),
                            holidayDetailDTO.getWorkingDays(), loanApplicationTerms.isSkipRepaymentOnFirstDayofMonth(),
                            loanApplicationTerms.getNumberOfdays());
                }
            }
            case YEARS -> idealDisbursementDate = firstRepaymentDate.minusYears(repaidEvery);
            case SEMI_MONTHLY ->
                idealDisbursementDate = SemiMonthlyScheduleDates.previous(firstRepaymentDate, loanApplicationTerms.semiMonthlyDueDays());
            case INVALID -> {
            }
            case WHOLE_TERM -> {
                // TODO: Implement getRepaymentPeriodDate for WHOLE_TERM
            }
        }

        return idealDisbursementDate;
    }

    /*
     * Mirror the forward generation (plusMonths + month-end strategy) when stepping back from the first due date,
     * otherwise the first period looks longer than it is and interest is charged from before the disbursement:
     *
     * - clamped first due date (31 January -> 28 February): plain minusMonths lands on 28 January, before the anchor
     * day, so the stepped-back date is snapped onto the anchor day again (FINERACT-2968);
     *
     * - first due date rolled forward to the 1st stands for the month before it, so stepping back has to start from
     * that month and land on the anchor day again - otherwise 1 March minus one month is 1 February.
     */
    private LocalDate idealDisbursementDateForMonthlyRepayments(final int repaidEvery, final LocalDate firstRepaymentDate,
            final LoanApplicationTerms loanApplicationTerms) {
        if (loanApplicationTerms.getSeedDate() == null) {
            return firstRepaymentDate.minusMonths(repaidEvery);
        }
        final MonthEndDueDateStrategy monthEndDueDateStrategy = loanApplicationTerms.getMonthEndDueDateStrategy();
        // no-op unless the strategy rolls forward
        final LocalDate unrolledFirstRepaymentDate = LoanApplicationTerms.unrollChainedDueDate(loanApplicationTerms, firstRepaymentDate);
        return (LocalDate) MonthlyDueDateResolver.adjustDate(unrolledFirstRepaymentDate.minusMonths(repaidEvery),
                loanApplicationTerms.getSeedDate(), PeriodFrequencyType.MONTHS, monthEndDueDateStrategy);
    }

    @Override
    public LocalDate generateNextScheduleDateStartingFromDisburseDate(LocalDate lastRepaymentDate,
            LoanApplicationTerms loanApplicationTerms, final HolidayDetailDTO holidayDetailDTO) {

        LocalDate generatedDate = loanApplicationTerms.getExpectedDisbursementDate();
        boolean isFirstRepayment = true;
        while (!DateUtils.isAfter(generatedDate, lastRepaymentDate)) {
            generatedDate = generateNextRepaymentDate(generatedDate, loanApplicationTerms, isFirstRepayment);
            isFirstRepayment = false;
        }
        generatedDate = adjustRepaymentDate(generatedDate, loanApplicationTerms, holidayDetailDTO).getChangedScheduleDate();
        return generatedDate;
    }

    @Override
    public LocalDate generateNextScheduleDateStartingFromDisburseDateOrRescheduleDate(LocalDate lastRepaymentDate,
            LoanApplicationTerms loanApplicationTerms, final HolidayDetailDTO holidayDetailDTO) {

        LocalDate generatedDate = loanApplicationTerms.getExpectedDisbursementDate();
        boolean isFirstRepayment = true;
        if (loanApplicationTerms.getNewScheduledDueDateStart() != null) {
            generatedDate = loanApplicationTerms.getNewScheduledDueDateStart();
            isFirstRepayment = false;
        }
        LocalDate adjustedDate = generatedDate;
        while (!DateUtils.isAfter(adjustedDate, lastRepaymentDate)) {
            generatedDate = generateNextRepaymentDate(generatedDate, loanApplicationTerms, isFirstRepayment);
            adjustedDate = adjustRepaymentDate(generatedDate, loanApplicationTerms, holidayDetailDTO).getChangedScheduleDate();
            isFirstRepayment = false;
        }
        return adjustedDate;
    }

    public LocalDate generateNextRepaymentDateWhenHolidayApply(final LocalDate lastRepaymentDate,
            final LoanApplicationTerms loanApplicationTerms) {
        LocalDate seedDate;
        String reccuringString;
        Calendar currentCalendar = loanApplicationTerms.getLoanCalendar();
        LocalDate dueRepaymentPeriodDate = lastRepaymentDate;
        if (currentCalendar != null) {
            // If we have currentCalendar object, this means there is a
            // calendar associated with
            // the loan, and we should use it in order to calculate next
            // repayment

            CalendarHistory calendarHistory = null;
            CalendarHistoryDataWrapper calendarHistoryDataWrapper = loanApplicationTerms.getCalendarHistoryDataWrapper();
            if (calendarHistoryDataWrapper != null) {
                calendarHistory = loanApplicationTerms.getCalendarHistoryDataWrapper().getCalendarHistory(dueRepaymentPeriodDate);
            }

            // get the start date from the calendar history
            if (calendarHistory == null) {
                seedDate = currentCalendar.getStartDateLocalDate();
                reccuringString = currentCalendar.getRecurrence();
            } else {
                seedDate = calendarHistory.getStartDate();
                reccuringString = calendarHistory.getRecurrence();
            }

            dueRepaymentPeriodDate = CalendarUtils.getNextRepaymentMeetingDate(reccuringString, seedDate, lastRepaymentDate,
                    loanApplicationTerms.getRepaymentEvery(),
                    CalendarUtils.getMeetingFrequencyFromPeriodFrequencyType(loanApplicationTerms.getLoanTermPeriodFrequencyType()),
                    loanApplicationTerms.isSkipRepaymentOnFirstDayofMonth(), loanApplicationTerms.getNumberOfdays());
        }

        return dueRepaymentPeriodDate;
    }
}
