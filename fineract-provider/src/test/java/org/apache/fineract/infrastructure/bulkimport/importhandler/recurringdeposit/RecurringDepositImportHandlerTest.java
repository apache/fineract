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
package org.apache.fineract.infrastructure.bulkimport.importhandler.recurringdeposit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.List;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.RecurringDepositConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RecurringDepositImportHandlerTest {

    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final CommandProcessingResult result = mock(CommandProcessingResult.class);
    private final RecurringDepositImportHandler handler = new RecurringDepositImportHandler(commands);

    @Test
    void createsApprovesAndActivatesInOrder() throws IOException {
        when(commands.logCommandSource(any(CommandWrapper.class))).thenReturn(result);
        when(result.getSavingsId()).thenReturn(73L);
        try (Workbook workbook = new HSSFWorkbook()) {
            Sheet sheet = createSheets(workbook);
            Row row = addRow(sheet, 1);
            row.createCell(RecurringDepositConstants.APPROVED_DATE_COL).setCellValue("2024-01-16");
            row.createCell(RecurringDepositConstants.ACTIVATION_DATE_COL).setCellValue("2024-01-17");

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
            assertThat(status(sheet, 1)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            ArgumentCaptor<CommandWrapper> captured = ArgumentCaptor.forClass(CommandWrapper.class);
            verify(commands, times(3)).logCommandSource(captured.capture());
            List<CommandWrapper> requests = captured.getAllValues();
            assertThat(requests).extracting(CommandWrapper::getActionName).containsExactly("CREATE", "APPROVE", "ACTIVATE");
            assertThat(requests.get(1).getSavingsId()).isEqualTo(73L);
            assertThat(requests.get(2).getSavingsId()).isEqualTo(73L);
        }
    }

    @Test
    void createsWithoutApprovalOrActivationWhenDatesAreAbsent() throws IOException {
        when(commands.logCommandSource(any(CommandWrapper.class))).thenReturn(result);
        when(result.getSavingsId()).thenReturn(74L);
        try (Workbook workbook = new HSSFWorkbook()) {
            Sheet sheet = createSheets(workbook);
            addRow(sheet, 1);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
            assertThat(status(sheet, 1)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            ArgumentCaptor<CommandWrapper> captured = ArgumentCaptor.forClass(CommandWrapper.class);
            verify(commands).logCommandSource(captured.capture());
            assertThat(captured.getValue().getActionName()).isEqualTo("CREATE");
            assertThat(captured.getValue().getJson()).doesNotContain("withdrawalFeeForTransfers");
        }
    }

    @Test
    void retryAfterApprovalFailureDoesNotCreateAnotherAccount() throws IOException {
        try (Workbook workbook = new HSSFWorkbook()) {
            Sheet sheet = createSheets(workbook);
            Row row = addRow(sheet, 1);
            row.createCell(RecurringDepositConstants.STATUS_COL).setCellValue(TemplatePopulateImportConstants.STATUS_APPROVAL_FAILED);
            row.createCell(RecurringDepositConstants.SAVINGS_ID_COL).setCellValue(73);
            row.createCell(RecurringDepositConstants.APPROVED_DATE_COL).setCellValue("2024-01-16");
            row.createCell(RecurringDepositConstants.ACTIVATION_DATE_COL).setCellValue("2024-01-17");

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
            assertThat(status(sheet, 1)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            ArgumentCaptor<CommandWrapper> captured = ArgumentCaptor.forClass(CommandWrapper.class);
            verify(commands, times(2)).logCommandSource(captured.capture());
            assertThat(captured.getAllValues()).extracting(CommandWrapper::getActionName).containsExactly("APPROVE", "ACTIVATE");
            assertThat(captured.getAllValues()).extracting(CommandWrapper::getSavingsId).containsOnly(73L);
        }
    }

    @Test
    void malformedDateDoesNotPreventImportingTheNextRow() throws IOException {
        when(commands.logCommandSource(any(CommandWrapper.class))).thenReturn(result);
        when(result.getSavingsId()).thenReturn(75L);
        try (Workbook workbook = new HSSFWorkbook()) {
            Sheet sheet = createSheets(workbook);
            addRow(sheet, 1).createCell(RecurringDepositConstants.SUBMITTED_ON_DATE_COL).setCellValue("not a date");
            addRow(sheet, 2).createCell(RecurringDepositConstants.SUBMITTED_ON_DATE_COL).setCellValue("2024-01-15");

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isEqualTo(1);
            assertThat(status(sheet, 1)).contains("Unable to parse date");
            assertThat(status(sheet, 2)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(commands).logCommandSource(any(CommandWrapper.class));
        }
    }

    @Test
    void importedRowsAreSkippedAndAnEmptySheetDoesNotDispatch() throws IOException {
        try (Workbook workbook = new HSSFWorkbook()) {
            Sheet sheet = createSheets(workbook);
            Row row = addRow(sheet, 1);
            row.createCell(RecurringDepositConstants.STATUS_COL).setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isZero();
            assertThat(count.getErrorCount()).isZero();
            assertThat(status(sheet, 1)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
            verify(commands, never()).logCommandSource(any(CommandWrapper.class));
        }
    }

    private static Sheet createSheets(final Workbook workbook) {
        workbook.createSheet(TemplatePopulateImportConstants.PRODUCT_SHEET_NAME);
        workbook.createSheet(TemplatePopulateImportConstants.STAFF_SHEET_NAME);
        workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
        Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.RECURRING_DEPOSIT_SHEET_NAME);
        sheet.createRow(0).createCell(RecurringDepositConstants.OFFICE_NAME_COL).setCellValue("Office");
        return sheet;
    }

    private static Row addRow(final Sheet sheet, final int index) {
        Row row = sheet.createRow(index);
        row.createCell(RecurringDepositConstants.OFFICE_NAME_COL).setCellValue("Office");
        return row;
    }

    private static String status(final Sheet sheet, final int index) {
        return sheet.getRow(index).getCell(RecurringDepositConstants.STATUS_COL).getStringCellValue();
    }
}
