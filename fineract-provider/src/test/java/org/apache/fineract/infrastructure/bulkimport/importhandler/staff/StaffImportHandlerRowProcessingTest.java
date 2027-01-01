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
package org.apache.fineract.infrastructure.bulkimport.importhandler.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.LocalDate;
import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.infrastructure.bulkimport.constants.StaffConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.staff.command.StaffCreateCommand;
import org.apache.fineract.organisation.staff.data.StaffCreateRequest;
import org.apache.fineract.organisation.staff.data.StaffCreateResponse;
import org.apache.fineract.organisation.staff.data.StaffData;
import org.apache.fineract.organisation.staff.mapper.StaffDataMapper;
import org.apache.fineract.organisation.staff.mapper.StaffDateMapper;
import org.apache.fineract.useradministration.domain.AppUser;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class StaffImportHandlerRowProcessingTest {

    private final CommandDispatcher dispatcher = mock(CommandDispatcher.class);
    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final AppUser user = mock(AppUser.class);
    private final StaffDataMapper dataMapper = mock(StaffDataMapper.class);
    private final StaffDateMapper dateMapper = mock(StaffDateMapper.class);
    private final StaffImportHandler handler = new StaffImportHandler(dispatcher, dataMapper, dateMapper, context);

    @BeforeEach
    void allowStaffImport() {
        when(context.authenticatedUser()).thenReturn(user);
        when(user.hasNotPermissionForAnyOf("ALL_FUNCTIONS", "CREATE_STAFF")).thenReturn(false);
        when(dataMapper.map(any())).thenReturn(new StaffCreateRequest());
        when(dispatcher.dispatch(any(StaffCreateCommand.class))).thenReturn(StaffCreateResponse::new);
    }

    @Test
    void mapsOfficeAndStaffFieldsForEachRow() throws IOException {
        try (Workbook workbook = workbook()) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.EMPLOYEE_SHEET_NAME);
            Row row = addStaff(sheet, 1);
            row.createCell(StaffConstants.IS_LOAN_OFFICER).setCellValue(true);
            row.createCell(StaffConstants.IS_ACTIVE_COL).setCellValue(true);
            row.createCell(StaffConstants.EXTERNAL_ID_COL).setCellValue("external-1");
            row.createCell(StaffConstants.MOBILE_NO_COL).setCellValue("07123456789");

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
            ArgumentCaptor<StaffData> captured = ArgumentCaptor.forClass(StaffData.class);
            verify(dataMapper).map(captured.capture());
            StaffData staff = captured.getValue();
            assertThat(staff.getMobileNo()).isEqualTo("07123456789");
            assertThat(staff.getOfficeId()).isEqualTo(1L);
            assertThat(staff.getFirstname()).isEqualTo("First1");
            assertThat(staff.getLastname()).isEqualTo("Last1");
            assertThat(staff.getJoiningDate()).isEqualTo(LocalDate.of(2024, 1, 15));
            assertThat(staff.getExternalId()).isEqualTo("external-1");
            assertThat(staff.getIsLoanOfficer()).isTrue();
            assertThat(staff.getIsActive()).isTrue();
            assertThat(status(sheet, 1)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        }
    }

    @Test
    void malformedDateOnlyFailsItsRow() throws IOException {
        try (Workbook workbook = workbook()) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.EMPLOYEE_SHEET_NAME);
            addStaff(sheet, 1);
            addStaff(sheet, 2).getCell(StaffConstants.JOINED_ON_COL).setCellValue("not a date");
            addStaff(sheet, 3);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(2);
            assertThat(count.getErrorCount()).isEqualTo(1);
            assertThat(status(sheet, 1)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            assertThat(status(sheet, 2)).contains("Unable to parse date");
            assertThat(status(sheet, 3)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(dispatcher, times(2)).dispatch(any(StaffCreateCommand.class));
        }
    }

    @Test
    void dispatchFailureIsRecordedAndFollowingRowsContinue() throws IOException {
        when(dispatcher.dispatch(any(StaffCreateCommand.class))).thenThrow(new IllegalStateException("staff rejected"))
                .thenReturn(StaffCreateResponse::new);
        try (Workbook workbook = workbook()) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.EMPLOYEE_SHEET_NAME);
            addStaff(sheet, 1);
            addStaff(sheet, 2);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isEqualTo(1);
            assertThat(status(sheet, 1)).contains("staff rejected");
            assertThat(status(sheet, 2)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(dispatcher, times(2)).dispatch(any(StaffCreateCommand.class));
        }
    }

    @Test
    void retrySkipsPreviouslyImportedStaff() throws IOException {
        try (Workbook workbook = workbook()) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.EMPLOYEE_SHEET_NAME);
            Row imported = addStaff(sheet, 1);
            imported.createCell(StaffConstants.STATUS_COL).setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            addStaff(sheet, 2);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
            ArgumentCaptor<StaffData> captured = ArgumentCaptor.forClass(StaffData.class);
            verify(dataMapper).map(captured.capture());
            assertThat(captured.getValue().getFirstname()).isEqualTo("First2");
            assertThat(status(sheet, 2)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        }
    }

    @Test
    void emptySheetDoesNotDispatch() throws IOException {
        try (Workbook workbook = workbook()) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.EMPLOYEE_SHEET_NAME);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isZero();
            assertThat(count.getErrorCount()).isZero();
            assertThat(status(sheet, 0)).isEqualTo(TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
            verify(dispatcher, never()).dispatch(any(StaffCreateCommand.class));
        }
    }

    private static Workbook workbook() {
        Workbook workbook = new HSSFWorkbook();
        Sheet offices = workbook.createSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);
        Row header = offices.createRow(0);
        header.createCell(0).setCellValue("Id");
        header.createCell(1).setCellValue("Office Name");
        Row office = offices.createRow(1);
        office.createCell(0).setCellValue(1);
        office.createCell(1).setCellValue("Head Office");
        Sheet staff = workbook.createSheet(TemplatePopulateImportConstants.EMPLOYEE_SHEET_NAME);
        staff.createRow(0).createCell(StaffConstants.OFFICE_NAME_COL).setCellValue("Office");
        return workbook;
    }

    private static Row addStaff(final Sheet sheet, final int index) {
        Row row = sheet.createRow(index);
        row.createCell(StaffConstants.OFFICE_NAME_COL).setCellValue("Head Office");
        row.createCell(StaffConstants.FIRST_NAME_COL).setCellValue("First" + index);
        row.createCell(StaffConstants.LAST_NAME_COL).setCellValue("Last" + index);
        row.createCell(StaffConstants.JOINED_ON_COL).setCellValue(LocalDate.of(2024, 1, 15));
        return row;
    }

    private static String status(final Sheet sheet, final int index) {
        return sheet.getRow(index).getCell(StaffConstants.STATUS_COL).getStringCellValue();
    }
}
