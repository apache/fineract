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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.infrastructure.bulkimport.constants.CenterConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.calendar.command.CalendarCreateCommand;
import org.apache.fineract.portfolio.calendar.data.CalendarCreateResponse;
import org.apache.fineract.portfolio.group.command.CenterCreateCommand;
import org.apache.fineract.portfolio.group.data.GroupCreateResponse;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;

class CenterImportHandlerPermissionTest {

    private static final long CREATED_CENTER_ID = 10L;

    private final CommandDispatcher dispatcher = mock(CommandDispatcher.class);
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 6))));
        when(dispatcher.dispatch(any(CenterCreateCommand.class))).thenReturn(
                () -> GroupCreateResponse.builder().resourceId(CREATED_CENTER_ID).groupId(CREATED_CENTER_ID).officeId(1L).build());
        when(dispatcher.dispatch(any(CalendarCreateCommand.class))).thenReturn(CalendarCreateResponse::new);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void userWithoutCreateCenterFailsEveryRowBeforeParsingAndCreatesNothing() throws Exception {
        when(context.authenticatedUser()).thenReturn(appUserWith(new Permission("portfolio_center", "CENTER", "READ")));

        try (Workbook workbook = centerWorkbook()) {
            final Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
            addCenter(sheet, 1, false);
            addCenter(sheet, 2, false).createCell(CenterConstants.SUBMITTED_ON_DATE_COL).setCellValue("not a date");
            final Row createdEarlier = addCenter(sheet, 3, false);
            createdEarlier.createCell(CenterConstants.STATUS_COL).setCellValue(TemplatePopulateImportConstants.STATUS_MEETING_FAILED);
            createdEarlier.createCell(CenterConstants.CENTER_ID_COL).setCellValue(77);
            addCenter(sheet, 4, false).createCell(CenterConstants.STATUS_COL).setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

            final Count count = handler().process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isZero();
            assertThat(count.getErrorCount()).isEqualTo(3);
            assertThat(cell(sheet, 1, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CREATION_FAILED);
            assertThat(cell(sheet, 1, CenterConstants.FAILURE_COL)).isEqualTo(CenterImportHandler.NO_AUTHORITY_TO_CREATE_CENTERS);
            assertThat(cell(sheet, 2, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CREATION_FAILED);
            assertThat(cell(sheet, 2, CenterConstants.FAILURE_COL)).isEqualTo(CenterImportHandler.NO_AUTHORITY_TO_CREATE_CENTERS);
            // the center of row 3 exists already: it keeps its status and id so that a later run does not create it again
            assertThat(cell(sheet, 3, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_MEETING_FAILED);
            assertThat(sheet.getRow(3).getCell(CenterConstants.CENTER_ID_COL).getNumericCellValue()).isEqualTo(77);
            assertThat(cell(sheet, 3, CenterConstants.FAILURE_COL)).isEqualTo(CenterImportHandler.NO_AUTHORITY_TO_CREATE_CENTERS);
            assertThat(cell(sheet, 4, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            assertThat(cell(sheet, 0, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
            assertThat(cell(sheet, 0, CenterConstants.FAILURE_COL)).isEqualTo(TemplatePopulateImportConstants.FAILURE_COL_REPORT_HEADER);
            verify(context, times(1)).authenticatedUser();
            verifyNoInteractions(dispatcher);
        }
    }

    @Test
    void userWithCreateCenterImportsCenters() throws Exception {
        when(context.authenticatedUser()).thenReturn(appUserWith(new Permission("portfolio_center", "CENTER", "CREATE")));

        try (Workbook workbook = centerWorkbook()) {
            final Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
            addCenter(sheet, 1, false);
            addCenter(sheet, 2, false);

            final Count count = handler().process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(2);
            assertThat(count.getErrorCount()).isZero();
            assertThat(cell(sheet, 1, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            assertThat(cell(sheet, 2, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(context, times(1)).authenticatedUser();
            verify(dispatcher, times(2)).dispatch(any(CenterCreateCommand.class));
            verify(dispatcher, never()).dispatch(any(CalendarCreateCommand.class));
        }
    }

    @Test
    void userWithoutCreateCalendarGetsMeetingFailedForRowsWithAMeeting() throws Exception {
        when(context.authenticatedUser()).thenReturn(appUserWith(new Permission("portfolio_center", "CENTER", "CREATE")));

        try (Workbook workbook = centerWorkbook()) {
            final Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
            addCenter(sheet, 1, true);
            addCenter(sheet, 2, false);

            final Count count = handler().process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isEqualTo(1);
            assertThat(cell(sheet, 1, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_MEETING_FAILED);
            assertThat(sheet.getRow(1).getCell(CenterConstants.CENTER_ID_COL).getNumericCellValue()).isEqualTo(CREATED_CENTER_ID);
            assertThat(cell(sheet, 1, CenterConstants.FAILURE_COL)).isEqualTo(CenterImportHandler.NO_AUTHORITY_TO_CREATE_CALENDARS);
            assertThat(cell(sheet, 2, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(dispatcher, times(2)).dispatch(any(CenterCreateCommand.class));
            verify(dispatcher, never()).dispatch(any(CalendarCreateCommand.class));
        }
    }

    @Test
    void userWithCreateCenterAndCreateCalendarImportsCentersWithMeetings() throws Exception {
        when(context.authenticatedUser()).thenReturn(appUserWith(new Permission("portfolio_center", "CENTER", "CREATE"),
                new Permission("portfolio", "CALENDAR", "CREATE")));

        try (Workbook workbook = centerWorkbook()) {
            final Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
            addCenter(sheet, 1, true);

            final Count count = handler().process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
            assertThat(cell(sheet, 1, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(dispatcher, times(1)).dispatch(any(CenterCreateCommand.class));
            verify(dispatcher, times(1)).dispatch(any(CalendarCreateCommand.class));
        }
    }

    @Test
    void superUserWithAllFunctionsImportsCentersWithMeetings() throws Exception {
        when(context.authenticatedUser()).thenReturn(appUserWith(new Permission("special", "FUNCTIONS", "ALL")));

        try (Workbook workbook = centerWorkbook()) {
            final Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME);
            addCenter(sheet, 1, true);

            final Count count = handler().process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
            assertThat(cell(sheet, 1, CenterConstants.STATUS_COL)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(dispatcher, times(1)).dispatch(any(CenterCreateCommand.class));
            verify(dispatcher, times(1)).dispatch(any(CalendarCreateCommand.class));
        }
    }

    private CenterImportHandler handler() {
        return new CenterImportHandler(dispatcher, context);
    }

    private static AppUser appUserWith(final Permission... permissions) {
        final Role role = new Role("test-role", "test role");
        for (final Permission permission : permissions) {
            role.updatePermission(permission, true);
        }
        final User springUser = new User("importer", "pass", List.of());
        return new AppUser(null, springUser, new HashSet<>(Set.of(role)), "importer@example.org", "Import", "User", null, false, false);
    }

    private static Workbook centerWorkbook() {
        final Workbook workbook = new HSSFWorkbook();
        workbook.createSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME).createRow(0).createCell(CenterConstants.CENTER_NAME_COL)
                .setCellValue("Center Name*");
        final Sheet offices = workbook.createSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);
        offices.createRow(0).createCell(1).setCellValue("Office Name");
        final Row headOffice = offices.createRow(1);
        headOffice.createCell(0).setCellValue(1);
        headOffice.createCell(1).setCellValue("Head Office");
        workbook.createSheet(TemplatePopulateImportConstants.STAFF_SHEET_NAME);
        return workbook;
    }

    private static Row addCenter(final Sheet sheet, final int rowIndex, final boolean withMeeting) {
        final Row row = sheet.createRow(rowIndex);
        row.createCell(CenterConstants.CENTER_NAME_COL).setCellValue("Center " + rowIndex);
        row.createCell(CenterConstants.OFFICE_NAME_COL).setCellValue("Head Office");
        row.createCell(CenterConstants.ACTIVE_COL).setCellValue(false);
        row.createCell(CenterConstants.SUBMITTED_ON_DATE_COL).setCellValue(LocalDate.of(2024, 1, 15));
        if (withMeeting) {
            row.createCell(CenterConstants.MEETING_START_DATE_COL).setCellValue(LocalDate.of(2024, 2, 1));
            row.createCell(CenterConstants.IS_REPEATING_COL).setCellValue(false);
        }
        return row;
    }

    private static String cell(final Sheet sheet, final int rowIndex, final int column) {
        return sheet.getRow(rowIndex).getCell(column).getStringCellValue();
    }
}
