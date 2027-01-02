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

import jakarta.ws.rs.core.MultivaluedMap;
import jakarta.ws.rs.core.Response;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.fortuna.ical4j.model.Date;
import net.fortuna.ical4j.model.Recur;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.campaigns.jobs.ReportOutputFiles;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.dataqueries.domain.Report;
import org.apache.fineract.infrastructure.dataqueries.service.ReadReportingService;
import org.apache.fineract.infrastructure.report.provider.ReportingProcessServiceProvider;
import org.apache.fineract.infrastructure.report.service.ReportingProcessService;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobPreviousRunStatus;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobStretchyReportParamDateOption;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJob;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJobRepository;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJobRunHistory;
import org.apache.fineract.infrastructure.reportmailingjob.domain.ReportMailingJobRunHistoryRepository;
import org.apache.fineract.infrastructure.reportmailingjob.service.ReportMailingJobEmailService;
import org.apache.fineract.infrastructure.reportmailingjob.util.ReportMailingJobDateUtil;
import org.apache.fineract.infrastructure.reportmailingjob.validation.ReportMailingJobValidator;
import org.apache.fineract.portfolio.calendar.service.CalendarUtils;
import org.glassfish.jersey.internal.util.collection.MultivaluedStringMap;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

@Slf4j
@RequiredArgsConstructor
public class ExecuteReportMailingJobsTasklet implements Tasklet {

    private final ReportMailingJobRepository reportMailingJobRepository;
    private final ReportMailingJobValidator reportMailingJobValidator;
    private final ReadReportingService readReportingService;
    private final ReportingProcessServiceProvider reportingProcessServiceProvider;
    private final ReportMailingJobEmailService reportMailingJobEmailService;
    private final ReportMailingJobRunHistoryRepository reportMailingJobRunHistoryRepository;
    private final FineractProperties fineractProperties;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws Exception {
        final Collection<ReportMailingJob> reportMailingJobCollection = reportMailingJobRepository.findByIsActiveTrueAndIsDeletedFalse();

        for (ReportMailingJob reportMailingJob : reportMailingJobCollection) {
            final LocalDateTime localDateTimeOftenant = DateUtils.getLocalDateTimeOfTenant();
            final LocalDateTime nextRunDateTime = reportMailingJob.getNextRunDateTime();

            if (nextRunDateTime != null && DateUtils.isBefore(nextRunDateTime, localDateTimeOftenant)) {
                final ReportMailingJobEmailAttachmentFileFormat emailAttachmentFileFormat = ReportMailingJobEmailAttachmentFileFormat
                        .newInstance(reportMailingJob.getEmailAttachmentFileFormat());

                if (emailAttachmentFileFormat != null && emailAttachmentFileFormat != ReportMailingJobEmailAttachmentFileFormat.INVALID) {
                    final Report stretchyReport = reportMailingJob.getStretchyReport();
                    final String reportName = (stretchyReport != null) ? stretchyReport.getReportName() : null;
                    final StringBuilder errorLog = new StringBuilder();
                    final Map<String, String> validateStretchyReportParamMap = reportMailingJobValidator
                            .validateStretchyReportParamMap(reportMailingJob.getStretchyReportParamMap());
                    MultivaluedMap<String, String> reportParams = new MultivaluedStringMap();

                    if (validateStretchyReportParamMap != null) {

                        for (Map.Entry<String, String> validateStretchyReportParamMapEntry : validateStretchyReportParamMap.entrySet()) {
                            String key = validateStretchyReportParamMapEntry.getKey();
                            String value = validateStretchyReportParamMapEntry.getValue();

                            if (key != null && key.toLowerCase(Locale.ROOT).contains("date")) {
                                ReportMailingJobStretchyReportParamDateOption reportMailingJobStretchyReportParamDateOption = ReportMailingJobStretchyReportParamDateOption
                                        .newInstance(value);

                                if (reportMailingJobStretchyReportParamDateOption != ReportMailingJobStretchyReportParamDateOption.INVALID) {
                                    value = ReportMailingJobDateUtil.getDateAsString(reportMailingJobStretchyReportParamDateOption);
                                }
                            }

                            reportParams.add(key, value);
                        }
                    }

                    generateReportOutputStream(reportMailingJob, emailAttachmentFileFormat, reportParams, reportName, errorLog);

                    updateReportMailingJobAfterJobExecution(reportMailingJob, errorLog, localDateTimeOftenant);
                }
            }
        }
        return RepeatStatus.FINISHED;
    }

    private void generateReportOutputStream(final ReportMailingJob reportMailingJob,
            final ReportMailingJobEmailAttachmentFileFormat emailAttachmentFileFormat, final MultivaluedMap<String, String> reportParams,
            final String reportName, final StringBuilder errorLog) {
        try {
            final String reportType = readReportingService.getReportType(reportName, false);
            final ReportingProcessService reportingProcessService = reportingProcessServiceProvider.findReportingProcessService(reportType);

            if (reportingProcessService != null) {
                final Response processReport = reportingProcessService.processRequest(reportName, reportParams);
                final Object responseObject = (processReport != null) ? processReport.getEntity() : null;

                if (responseObject != null && responseObject.getClass().equals(ByteArrayOutputStream.class)) {
                    final ByteArrayOutputStream byteArrayOutputStream = (ByteArrayOutputStream) responseObject;
                    final Path fileLocation = Path.of(fineractProperties.getContent().getFilesystem().getRootFolder());
                    final Path fileName = ReportOutputFiles.resolve(fileLocation, reportName, emailAttachmentFileFormat.getValue());

                    if (!Files.isDirectory(fileLocation)) {
                        Files.createDirectories(fileLocation);
                    }

                    if (byteArrayOutputStream.size() == 0) {
                        errorLog.append("Report processing failed, empty output stream created");
                    } else if ((errorLog != null && errorLog.length() == 0) && (byteArrayOutputStream.size() > 0)) {
                        sendReportFileToEmailRecipients(reportMailingJob, fileName, byteArrayOutputStream, errorLog);
                    }
                } else {
                    errorLog.append("Response object entity is not equal to ByteArrayOutputStream ---------- ");
                }
            } else {
                errorLog.append(ReportingProcessServiceProvider.SERVICE_MISSING).append(reportType);
            }
        } catch (Exception e) {
            errorLog.append("The ReportMailingJobWritePlatformServiceImpl.generateReportOutputStream method threw an Exception: ").append(e)
                    .append(" ---------- ");
        }
    }

    private void updateReportMailingJobAfterJobExecution(final ReportMailingJob reportMailingJob, final StringBuilder errorLog,
            final LocalDateTime jobStartDateTime) {
        final String recurrence = reportMailingJob.getRecurrence();
        final LocalDateTime nextRunDateTime = reportMailingJob.getNextRunDateTime();
        ReportMailingJobPreviousRunStatus reportMailingJobPreviousRunStatus = ReportMailingJobPreviousRunStatus.SUCCESS;

        reportMailingJob.setPreviousRunErrorLog(null);

        if (errorLog != null && errorLog.length() > 0) {
            reportMailingJobPreviousRunStatus = ReportMailingJobPreviousRunStatus.ERROR;
            reportMailingJob.setPreviousRunErrorLog(errorLog.toString());
        }

        reportMailingJob.increaseNumberOfRunsByOne();
        reportMailingJob.setPreviousRunStatus(reportMailingJobPreviousRunStatus.getValue());
        reportMailingJob.setPreviousRunDateTime(reportMailingJob.getNextRunDateTime());

        if (StringUtils.isEmpty(recurrence)) {
            reportMailingJob.setActive(false);

            reportMailingJob.setNextRunDateTime(null);
        } else if (nextRunDateTime != null) {
            final LocalDateTime nextRecurringDateTime = createNextRecurringDateTime(reportMailingJob, jobStartDateTime);

            reportMailingJob.setNextRunDateTime(nextRecurringDateTime);
        }

        reportMailingJobRepository.save(reportMailingJob);

        createReportMailingJobRunHistroryAfterJobExecution(reportMailingJob, errorLog, jobStartDateTime,
                reportMailingJobPreviousRunStatus.getValue());
    }

    private void sendReportFileToEmailRecipients(final ReportMailingJob reportMailingJob, final Path fileName,
            final ByteArrayOutputStream byteArrayOutputStream, final StringBuilder errorLog) {
        final Set<String> emailRecipients = this.reportMailingJobValidator.validateEmailRecipients(reportMailingJob.getEmailRecipients());

        try {
            final Path parent = fileName.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            final File file = fileName.toFile();
            try (var outputStream = Files.newOutputStream(fileName)) {
                byteArrayOutputStream.writeTo(outputStream);
            }

            for (String emailRecipient : emailRecipients) {
                final ReportMailingJobEmailData reportMailingJobEmailData = new ReportMailingJobEmailData().setTo(emailRecipient)
                        .setText(reportMailingJob.getEmailMessage()).setSubject(reportMailingJob.getEmailSubject()).setAttachment(file);

                reportMailingJobEmailService.sendEmailWithAttachment(reportMailingJobEmailData);
            }
        } catch (IOException e) {
            errorLog.append("The ReportMailingJobWritePlatformServiceImpl.sendReportFileToEmailRecipients method threw an IOException "
                    + "exception: ").append(e).append(" ---------- ");
        }
    }

    /**
     * The first date of the recurrence after the current run that is still to come, at the time of day of the start of
     * the job. Dates that were missed are skipped. Returns null if the recurrence has ended, for example with UNTIL or
     * COUNT.
     */
    private LocalDateTime createNextRecurringDateTime(final ReportMailingJob reportMailingJob, final LocalDateTime jobStartDateTime) {
        final Recur recurrence = StringUtils.isBlank(reportMailingJob.getRecurrence()) ? null
                : CalendarUtils.getICalRecur(reportMailingJob.getRecurrence());
        if (recurrence == null) {
            return null;
        }

        final LocalDateTime firstRunDateTime = reportMailingJob.getStartDateTime();
        final LocalDate currentRunDate = reportMailingJob.getNextRunDateTime().toLocalDate();
        final LocalDate yesterday = jobStartDateTime.toLocalDate().minusDays(1);

        // CalendarUtils.getNextRecurringDate would move the last day of a month back to the day of the first run
        final Date firstRunDate = toICalDate(firstRunDateTime.toLocalDate());
        Date nextDate = recurrence.getNextDate(firstRunDate,
                toICalDate(DateUtils.isBefore(currentRunDate, yesterday) ? yesterday : currentRunDate));

        while (nextDate != null) {
            final LocalDateTime nextRunDateTime = LocalDate.ofInstant(nextDate.toInstant(), ZoneId.systemDefault())
                    .atTime(firstRunDateTime.toLocalTime());
            if (DateUtils.isAfter(nextRunDateTime, jobStartDateTime)) {
                return nextRunDateTime;
            }
            nextDate = recurrence.getNextDate(firstRunDate, nextDate);
        }

        return null;
    }

    /** ical4j keeps a date as the start of the day in the time zone of the server. */
    private static Date toICalDate(final LocalDate date) {
        return new Date(java.util.Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()));
    }

    private void createReportMailingJobRunHistroryAfterJobExecution(final ReportMailingJob reportMailingJob, final StringBuilder errorLog,
            final LocalDateTime jobStartDateTime, final String jobRunStatus) {
        final LocalDateTime jobEndDateTime = DateUtils.getLocalDateTimeOfTenant();
        final String errorLogToString = (errorLog != null) ? errorLog.toString() : null;
        final ReportMailingJobRunHistory reportMailingJobRunHistory = ReportMailingJobRunHistory.newInstance(reportMailingJob,
                jobStartDateTime, jobEndDateTime, jobRunStatus, null, errorLogToString);

        reportMailingJobRunHistoryRepository.save(reportMailingJobRunHistory);
    }
}
