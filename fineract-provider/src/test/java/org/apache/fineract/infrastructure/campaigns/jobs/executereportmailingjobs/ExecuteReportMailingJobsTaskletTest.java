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
package org.apache.fineract.infrastructure.campaigns.jobs.executereportmailingjobs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.domain.Report;
import org.apache.fineract.infrastructure.dataqueries.service.ReadReportingService;
import org.apache.fineract.infrastructure.report.provider.ReportingProcessServiceProvider;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJob;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJobRepository;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJobRunHistory;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJobRunHistoryRepository;
import org.apache.fineract.infrastructure.reportmailingjob.service.ReportMailingJobEmailService;
import org.apache.fineract.infrastructure.reportmailingjob.validation.ReportMailingJobValidator;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExecuteReportMailingJobsTaskletTest {

    @Mock
    private ReportMailingJobRepository reportMailingJobRepository;
    @Mock
    private ReportMailingJobValidator reportMailingJobValidator;
    @Mock
    private ReadReportingService readReportingService;
    @Mock
    private ReportingProcessServiceProvider reportingProcessServiceProvider;
    @Mock
    private ReportMailingJobEmailService reportMailingJobEmailService;
    @Mock
    private ReportMailingJobRunHistoryRepository reportMailingJobRunHistoryRepository;
    @Mock
    private FineractProperties fineractProperties;
    @InjectMocks
    private ExecuteReportMailingJobsTasklet tasklet;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", ZoneId.systemDefault().getId(), null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @CsvSource({ //
            "FREQ=DAILY;INTERVAL=1, 2026-01-02T09:05:00, 2026-01-03T09:05:00", //
            "FREQ=DAILY;INTERVAL=1, 2026-01-02T23:59:58, 2026-01-03T23:59:58", //
            "FREQ=DAILY;INTERVAL=1, 2025-12-31T00:00:00, 2026-01-01T00:00:00", //
            "FREQ=DAILY;INTERVAL=3, 2026-01-02T09:05:00, 2026-01-05T09:05:00", //
            "FREQ=WEEKLY;INTERVAL=1;BYDAY=MO, 2026-01-05T09:05:00, 2026-01-12T09:05:00", //
            "'FREQ=WEEKLY;INTERVAL=1;BYDAY=TU,MO', 2026-01-05T09:05:00, 2026-01-06T09:05:00", //
            "'FREQ=WEEKLY;INTERVAL=1;BYDAY=TU,MO', 2026-01-06T09:05:00, 2026-01-12T09:05:00", //
            "FREQ=MONTHLY;INTERVAL=1, 2026-01-15T14:30:00, 2026-02-15T14:30:00", //
            "FREQ=YEARLY;INTERVAL=6, 2026-01-02T09:05:00, 2032-01-02T09:05:00" })
    void recurringJobIsNextDueOnTheNextDateAtTheSameTime(final String recurrence, final LocalDateTime start, final LocalDateTime next)
            throws Exception {
        final ReportMailingJob job = job(recurrence, start);

        runAt(start.plusSeconds(1));

        assertThat(job.getNextRunDateTime()).isEqualTo(next);
        assertThat(job.getPreviousRunDateTime()).isEqualTo(start);
        assertThat(job.getNumberOfRuns()).isEqualTo(1);
        assertThat(job.isActive()).isTrue();
        verify(reportMailingJobRepository).save(job);
        verify(reportMailingJobRunHistoryRepository).save(any(ReportMailingJobRunHistory.class));
    }

    @ParameterizedTest
    @CsvSource({ //
            "FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=-1, 2026-04-30, 2026-05-31 2026-06-30 2026-07-31 2026-08-31", //
            "FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=-1, 2026-01-31, 2026-02-28 2026-03-31 2026-04-30 2026-05-31", //
            "FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=30, 2026-01-29, 2026-01-30 2026-03-30 2026-04-30 2026-05-30", //
            "FREQ=MONTHLY;INTERVAL=1;BYDAY=-1FR, 2026-01-30, 2026-02-27 2026-03-27 2026-04-24 2026-05-29", //
            "FREQ=DAILY;INTERVAL=1;COUNT=3, 2026-01-02, 2026-01-03 2026-01-04 null", //
            "FREQ=DAILY;INTERVAL=1;UNTIL=20260103, 2026-01-02, 2026-01-03 null" })
    void everyRunMovesTheJobToTheNextDateOfItsRecurrence(final String recurrence, final LocalDate start, final String nextDates)
            throws Exception {
        final ReportMailingJob job = job(recurrence, start.atTime(9, 5));

        for (final String nextDate : nextDates.split(" ")) {
            runAt(job.getNextRunDateTime().plusMinutes(10));

            assertThat(job.getNextRunDateTime()).isEqualTo("null".equals(nextDate) ? null : LocalDate.parse(nextDate).atTime(9, 5));
        }
    }

    @ParameterizedTest
    @CsvSource({ //
            "FREQ=DAILY;INTERVAL=1, 2026-01-12T09:04:59, 2026-01-12T09:05:00", //
            "FREQ=DAILY;INTERVAL=1, 2026-01-12T09:05:00, 2026-01-13T09:05:00", //
            "FREQ=DAILY;INTERVAL=1, 2026-01-12T09:05:01, 2026-01-13T09:05:00", //
            "FREQ=DAILY;INTERVAL=3, 2026-01-12T10:00:00, 2026-01-14T09:05:00", //
            "FREQ=DAILY;INTERVAL=1;COUNT=3, 2026-01-12T10:00:00, ", //
            "FREQ=DAILY;INTERVAL=1;UNTIL=20260112, 2026-01-12T10:00:00, " })
    void overdueJobRunsOnceAndSkipsTheDatesItMissed(final String recurrence, final LocalDateTime now, final LocalDateTime next)
            throws Exception {
        final ReportMailingJob job = job(recurrence, LocalDateTime.of(2026, 1, 2, 9, 5));

        runAt(now);
        runAt(now);

        assertThat(job.getNextRunDateTime()).isEqualTo(next);
        assertThat(job.getNumberOfRuns()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = { "Pacific/Pago_Pago", "America/New_York", "UTC", "Asia/Kolkata", "Pacific/Kiritimati" })
    void nextRunDoesNotDependOnTheTimeZoneOfTheTenant(final String tenantTimeZone) throws Exception {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", tenantTimeZone, null));
        final LocalDateTime start = LocalDateTime.now(ZoneId.of(tenantTimeZone)).minusHours(1);
        final ReportMailingJob job = job("FREQ=DAILY;INTERVAL=1", start);

        tasklet.execute(null, null);

        assertThat(job.getNextRunDateTime()).isEqualTo(start.plusDays(1));
    }

    @Test
    void jobWithoutRecurrenceIsDeactivatedAfterItsRun() throws Exception {
        final LocalDateTime start = LocalDateTime.of(2026, 1, 2, 9, 5);
        final ReportMailingJob job = job(null, start);

        runAt(start.plusMinutes(1));

        assertThat(job.getNextRunDateTime()).isNull();
        assertThat(job.getNumberOfRuns()).isEqualTo(1);
        assertThat(job.isActive()).isFalse();
    }

    @Test
    void jobThatIsNotDueIsNotExecuted() throws Exception {
        final LocalDateTime start = LocalDateTime.of(2026, 1, 2, 9, 5);
        final ReportMailingJob job = job("FREQ=DAILY;INTERVAL=1", start);

        runAt(start.minusMinutes(1));

        assertThat(job.getNextRunDateTime()).isEqualTo(start);
        assertThat(job.getNumberOfRuns()).isZero();
        verify(reportMailingJobRepository, never()).save(any());
        verify(reportMailingJobRunHistoryRepository, never()).save(any());
    }

    private void runAt(final LocalDateTime now) throws Exception {
        try (MockedStatic<DateUtils> dateUtils = mockStatic(DateUtils.class, CALLS_REAL_METHODS)) {
            dateUtils.when(DateUtils::getLocalDateTimeOfTenant).thenReturn(now);
            tasklet.execute(null, null);
        }
    }

    private ReportMailingJob job(final String recurrence, final LocalDateTime start) {
        final ReportMailingJob job = ReportMailingJob
                .newInstance("Daily clients", null, start, recurrence, "ops@example.com", "Clients", "Attached",
                        ReportMailingJobEmailAttachmentFileFormat.CSV, mock(Report.class), null, true, mock(AppUser.class))
                .setNextRunDateTime(start);
        when(reportMailingJobRepository.findByIsActiveTrueAndIsDeletedFalse()).thenReturn(List.of(job));
        return job;
    }
}
