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
package org.apache.fineract.infrastructure.bulkimport.importhandler.center;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.infrastructure.bulkimport.constants.CenterConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.bulkimport.data.GlobalEntityType;
import org.apache.fineract.infrastructure.bulkimport.importhandler.BulkImportTemplateLayout;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandler;
import org.apache.fineract.infrastructure.bulkimport.importhandler.ImportHandlerUtils;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.data.EnumOptionData;
import org.apache.fineract.infrastructure.core.serialization.JsonParserHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.calendar.command.CalendarCreateCommand;
import org.apache.fineract.portfolio.calendar.data.CalendarCreateRequest;
import org.apache.fineract.portfolio.calendar.data.CalendarCreateResponse;
import org.apache.fineract.portfolio.calendar.data.CalendarData;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.fineract.portfolio.group.command.CenterCreateCommand;
import org.apache.fineract.portfolio.group.data.CenterCreateRequest;
import org.apache.fineract.portfolio.group.data.GroupCreateResponse;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class CenterImportHandler implements ImportHandler {

    public static final String EMPTY_STR = "";
    private static final Logger LOG = LoggerFactory.getLogger(CenterImportHandler.class);
    static final String NO_AUTHORITY_TO_CREATE_CENTERS = "User has no authority to create centers";
    static final String NO_AUTHORITY_TO_CREATE_CALENDARS = "User has no authority to create calendars";
    private final CommandDispatcher dispatcher;
    private final PlatformSecurityContext context;

    @Autowired
    public CenterImportHandler(final CommandDispatcher dispatcher, final PlatformSecurityContext context) {
        this.dispatcher = dispatcher;
        this.context = context;
    }

    @Override
    public Count process(final Workbook workbook, final String locale, final String dateFormat) {
        final AppUser user = this.context.authenticatedUser();
        if (user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CREATE_CENTER")) {
            final Sheet centerSheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
            final Count count = ImportHandlerUtils.rejectUnauthorizedRows(centerSheet, CenterConstants.STATUS_COL,
                    CenterConstants.FAILURE_COL, NO_AUTHORITY_TO_CREATE_CENTERS, GlobalEntityType.CENTERS);
            setReportHeaders(centerSheet);
            return count;
        }
        final boolean canCreateMeetings = !user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CREATE_CALENDAR");
        List<CenterRow> centers = new ArrayList<>();
        List<CalendarData> meetings = new ArrayList<>();
        List<String> statuses = new ArrayList<>();
        AtomicInteger errorCount = new AtomicInteger();
        readExcelFile(workbook, centers, meetings, statuses, locale, dateFormat, errorCount);
        return importEntity(workbook, centers, meetings, statuses, dateFormat, errorCount.get(), canCreateMeetings);
    }

    private void readExcelFile(final Workbook workbook, final List<CenterRow> centers, final List<CalendarData> meetings,
            final List<String> statuses, final String locale, final String dateFormat, final AtomicInteger errorCount) {
        Sheet centersSheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
        Integer noOfEntries = BulkImportTemplateLayout.of(GlobalEntityType.CENTERS).countRows(centersSheet);
        for (int rowIndex = 1; rowIndex <= noOfEntries; rowIndex++) {
            Row row;
            row = centersSheet.getRow(rowIndex);
            if (ImportHandlerUtils.isNotImported(row, CenterConstants.STATUS_COL)) {
                try {
                    String status = ImportHandlerUtils.readAsString(CenterConstants.STATUS_COL, row);
                    CenterRow centerData = readCenter(workbook, row, locale, dateFormat);
                    CalendarData calendarData = readMeeting(row, locale, dateFormat);
                    statuses.add(status);
                    centers.add(centerData);
                    meetings.add(calendarData);
                } catch (RuntimeException re) {
                    ImportHandlerUtils.logReadExcelError(re, centersSheet, rowIndex, CenterConstants.STATUS_COL, errorCount);
                }
            }
        }
    }

    private CalendarData readMeeting(final Row row, final String locale, final String dateFormat) {
        LocalDate meetingStartDate = ImportHandlerUtils.readAsDate(CenterConstants.MEETING_START_DATE_COL, row, dateFormat, locale);
        Boolean isRepeating = ImportHandlerUtils.readAsBoolean(CenterConstants.IS_REPEATING_COL, row);
        String frequency = ImportHandlerUtils.readAsString(CenterConstants.FREQUENCY_COL, row);
        EnumOptionData frequencyEnum = new EnumOptionData(null, null, ImportHandlerUtils.getFrequencyId(frequency));
        Integer interval = ImportHandlerUtils.readAsInt(CenterConstants.INTERVAL_COL, row);
        String repeatsOnDay = ImportHandlerUtils.readAsString(CenterConstants.REPEATS_ON_DAY_COL, row);
        EnumOptionData repeatsOnDayEnum = new EnumOptionData(null, null, ImportHandlerUtils.getRepeatsOnDayId(repeatsOnDay));
        if (meetingStartDate == null) {
            return null;
        } else {
            if (repeatsOnDay == null) {
                return CalendarData.importInstanceNoRepeatsOnDay(meetingStartDate, isRepeating, frequencyEnum, interval, row.getRowNum(),
                        locale, dateFormat);
            } else {
                return CalendarData.importInstanceWithRepeatsOnDay(meetingStartDate, isRepeating, frequencyEnum, interval, repeatsOnDayEnum,
                        row.getRowNum(), locale, dateFormat);
            }
        }
    }

    private CenterRow readCenter(final Workbook workbook, final Row row, final String locale, final String dateFormat) {
        String officeName = ImportHandlerUtils.readAsString(CenterConstants.OFFICE_NAME_COL, row);
        Long officeId = ImportHandlerUtils.getIdByName(workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME), officeName);
        String staffName = ImportHandlerUtils.readAsString(CenterConstants.STAFF_NAME_COL, row);
        Long staffId = ImportHandlerUtils.getIdByName(workbook.getSheet(TemplatePopulateImportConstants.STAFF_SHEET_NAME), staffName);

        String externalId = ImportHandlerUtils.readAsString(CenterConstants.EXTERNAL_ID_COL, row);
        Boolean active = ImportHandlerUtils.readAsBoolean(CenterConstants.ACTIVE_COL, row);
        LocalDate submittedOn = ImportHandlerUtils.readAsDate(CenterConstants.SUBMITTED_ON_DATE_COL, row, dateFormat, locale);
        LocalDate activationDate;
        if (Boolean.TRUE.equals(active)) {
            activationDate = ImportHandlerUtils.readAsDate(CenterConstants.ACTIVATION_DATE_COL, row, dateFormat, locale);
        } else {
            activationDate = submittedOn;
        }
        String centerName = ImportHandlerUtils.readAsString(CenterConstants.CENTER_NAME_COL, row);
        if (centerName == null || centerName.equals(EMPTY_STR)) {
            throw new IllegalArgumentException("Name is blank");
        }
        Set<Long> groupMembers = new LinkedHashSet<>();
        for (int cellNo = CenterConstants.GROUP_NAMES_STARTING_COL; cellNo < CenterConstants.GROUP_NAMES_ENDING_COL; cellNo++) {
            String groupName = ImportHandlerUtils.readAsString(cellNo, row);
            if (groupName == null || groupName.equals(EMPTY_STR)) {
                break;
            }
            Long groupId = ImportHandlerUtils.getIdByName(workbook.getSheet(TemplatePopulateImportConstants.GROUP_SHEET_NAME), groupName);
            if (groupId != null) {
                groupMembers.add(groupId);
            }
        }

        final Locale dateLocale = StringUtils.isBlank(locale) ? null : JsonParserHelper.localeFromString(locale);
        final CenterCreateRequest request = CenterCreateRequest.builder() //
                .name(centerName) //
                .officeId(officeId) //
                .staffId(staffId) //
                .externalId(externalId) //
                .active(active) //
                .activationDate(DateUtils.format(activationDate, dateFormat, dateLocale)) //
                .submittedOnDate(DateUtils.format(submittedOn, dateFormat, dateLocale)) //
                .groupMembers(groupMembers.isEmpty() ? null : groupMembers) //
                .locale(locale) //
                .dateFormat(dateFormat) //
                .build();
        return new CenterRow(row.getRowNum(), request);
    }

    private Count importEntity(final Workbook workbook, final List<CenterRow> centers, final List<CalendarData> meetings,
            final List<String> statuses, final String dateFormat, final int readErrorCount, final boolean canCreateMeetings) {
        int errorCount = readErrorCount;
        Sheet centerSheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
        int progressLevel = 0;
        String centerId = EMPTY_STR;
        int successCount = 0;
        String errorMessage;
        for (int i = 0; i < centers.size(); i++) {
            Row row = centerSheet.getRow(centers.get(i).rowIndex());
            Cell errorReportCell = row.createCell(CenterConstants.FAILURE_COL);
            Cell statusCell = row.createCell(CenterConstants.STATUS_COL);
            CommandProcessingResult result = null;
            try {
                String status = statuses.get(i);
                progressLevel = getProgressLevel(status);

                if (progressLevel == 0) {
                    result = importCenter(centers.get(i).request());
                    centerId = result.getGroupId().toString();
                    progressLevel = 1;
                } else {
                    centerId = Objects.requireNonNull(
                            ImportHandlerUtils.readAsInt(CenterConstants.CENTER_ID_COL, centerSheet.getRow(centers.get(i).rowIndex())))
                            .toString();
                }

                if (meetings.get(i) != null) {
                    if (!canCreateMeetings) {
                        throw new NoAuthorizationException(NO_AUTHORITY_TO_CREATE_CALENDARS);
                    }
                    progressLevel = importCenterMeeting(meetings, Objects.requireNonNull(result), i, dateFormat);
                }
                successCount++;
                statusCell.setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
                statusCell.setCellStyle(ImportHandlerUtils.getCellStyle(workbook, IndexedColors.LIGHT_GREEN));
            } catch (RuntimeException ex) {
                errorCount++;
                LOG.error("Runtime Exception occurred in importEntity function", ex);
                errorMessage = ImportHandlerUtils.getErrorMessage(ex);
                writeCenterErrorMessage(workbook, centerId, errorMessage, progressLevel, statusCell, errorReportCell, row);
            }
        }
        setReportHeaders(centerSheet);
        return Count.instance(successCount, errorCount);
    }

    private void writeCenterErrorMessage(final Workbook workbook, final String centerId, final String errorMessage, final int progressLevel,
            final Cell statusCell, final Cell errorReportCell, final Row row) {
        String status = EMPTY_STR;
        if (progressLevel == 0) {
            status = TemplatePopulateImportConstants.STATUS_CREATION_FAILED;
        } else if (progressLevel == 1) {
            status = TemplatePopulateImportConstants.STATUS_MEETING_FAILED;
        }
        statusCell.setCellValue(status);
        statusCell.setCellStyle(ImportHandlerUtils.getCellStyle(workbook, IndexedColors.RED));

        if (progressLevel > 0) {
            row.createCell(CenterConstants.CENTER_ID_COL).setCellValue(Integer.parseInt(centerId));
        }
        errorReportCell.setCellValue(errorMessage);
    }

    private int getProgressLevel(String status) {

        if (status == null || status.equals(TemplatePopulateImportConstants.STATUS_CREATION_FAILED)) {
            return 0;
        } else if (status.equals(TemplatePopulateImportConstants.STATUS_MEETING_FAILED)) {
            return 1;
        }
        return 0;
    }

    private CommandProcessingResult importCenter(final CenterCreateRequest request) {
        final CenterCreateCommand command = new CenterCreateCommand();
        command.setPayload(request);
        final GroupCreateResponse response = dispatcher.<CenterCreateRequest, GroupCreateResponse>dispatch(command).get();

        return new CommandProcessingResultBuilder() //
                .withOfficeId(response.getOfficeId()) //
                .withGroupId(response.getGroupId()) //
                .withEntityId(response.getResourceId()) //
                .build();
    }

    private void setReportHeaders(final Sheet sheet) {
        ImportHandlerUtils.writeString(CenterConstants.STATUS_COL, sheet.getRow(0),
                TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
        ImportHandlerUtils.writeString(CenterConstants.CENTER_ID_COL, sheet.getRow(0),
                TemplatePopulateImportConstants.CENTERID_COL_REPORT_HEADER);
        ImportHandlerUtils.writeString(CenterConstants.FAILURE_COL, sheet.getRow(0),
                TemplatePopulateImportConstants.FAILURE_COL_REPORT_HEADER);
    }

    /** A center read from the sheet, with the index of its row for the import report. */
    private record CenterRow(int rowIndex, CenterCreateRequest request) {
    }

    private Integer importCenterMeeting(final List<CalendarData> meetings, final CommandProcessingResult result, final int rowIndex,
            final String dateFormat) {
        CalendarData calendarData = meetings.get(rowIndex);
        calendarData.setTitle("centers_" + result.getGroupId().toString() + "_CollectionMeeting");

        final CalendarCreateCommand command = new CalendarCreateCommand();
        command.setPayload(
                ImportHandlerUtils.toCalendarCreateRequest(calendarData, CalendarEntityType.CENTERS, result.getGroupId(), dateFormat));
        final CalendarCreateResponse response = dispatcher.<CalendarCreateRequest, CalendarCreateResponse>dispatch(command).get();
        LOG.debug("Imported calendar {}", response.getResourceId());
        return 2;
    }

}
