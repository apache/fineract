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
package org.apache.fineract.infrastructure.bulkimport.importhandler.fixeddeposits;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.FixedDepositConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class FixedDepositImportHandlerTest {

    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final CommandProcessingResult result = mock(CommandProcessingResult.class);
    private final FixedDepositImportHandler handler = new FixedDepositImportHandler(commands);

    @Test
    void retryAfterClosureFailureClosesTheExistingAccount() throws IOException {
        when(result.getSavingsId()).thenReturn(73L);
        when(commands.logCommandSource(any(CommandWrapper.class))).thenReturn(result, result, result)
                .thenThrow(new IllegalArgumentException("Invalid closure date")).thenReturn(result);
        ByteArrayOutputStream report = new ByteArrayOutputStream();
        ArgumentCaptor<CommandWrapper> commandsSent = ArgumentCaptor.forClass(CommandWrapper.class);
        try (Workbook workbook = new HSSFWorkbook()) {
            Row row = createRow(workbook);
            row.createCell(FixedDepositConstants.APPROVED_DATE_COL).setCellValue("2024-01-16");
            row.createCell(FixedDepositConstants.ACTIVATION_DATE_COL).setCellValue("2024-01-17");
            row.createCell(FixedDepositConstants.CLOSED_ON_DATE).setCellValue("2024-01-18");

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isZero();
            assertThat(count.getErrorCount()).isOne();
            assertThat(row.getCell(FixedDepositConstants.SAVINGS_ID_COL).getNumericCellValue()).isEqualTo(73);
            assertThat(row.getCell(FixedDepositConstants.STATUS_COL).getStringCellValue())
                    .isEqualTo(TemplatePopulateImportConstants.STATUS_CLOSURE_FAILED);
            assertThat(row.getCell(FixedDepositConstants.FAILURE_REPORT_COL).getStringCellValue()).isEqualTo("Invalid closure date");
            workbook.write(report);
        }

        try (Workbook retry = new HSSFWorkbook(new ByteArrayInputStream(report.toByteArray()))) {
            Row row = retry.getSheet(TemplatePopulateImportConstants.FIXED_DEPOSIT_SHEET_NAME).getRow(1);
            row.getCell(FixedDepositConstants.CLOSED_ON_DATE).setCellValue("18 BadMonth 2025");
            Count count = handler.process(retry, "en", "dd MMMM yyyy");

            assertThat(count.getErrorCount()).isOne();
            assertThat(row.getCell(FixedDepositConstants.STATUS_COL).getStringCellValue())
                    .isEqualTo(TemplatePopulateImportConstants.STATUS_CLOSURE_FAILED);
            assertThat(row.getCell(FixedDepositConstants.FAILURE_REPORT_COL).getStringCellValue()).contains("18 BadMonth 2025");
            report.reset();
            retry.write(report);
        }

        try (Workbook retry = new HSSFWorkbook(new ByteArrayInputStream(report.toByteArray()))) {
            Row row = retry.getSheet(TemplatePopulateImportConstants.FIXED_DEPOSIT_SHEET_NAME).getRow(1);
            row.getCell(FixedDepositConstants.CLOSED_ON_DATE).setCellValue("18 January 2025");
            Count count = handler.process(retry, "en", "dd MMMM yyyy");

            verify(commands, times(5)).logCommandSource(commandsSent.capture());
            assertThat(commandsSent.getAllValues()).extracting(CommandWrapper::getActionName).containsExactly("CREATE", "APPROVE", "ACTIVATE",
                    "CLOSE", "CLOSE");
            assertThat(commandsSent.getValue().getSavingsId()).isEqualTo(73L);
            assertThat(commandsSent.getValue().getJson()).contains("18 January 2025");
            assertThat(count.getSuccessCount()).isOne();
            assertThat(count.getErrorCount()).isZero();
            assertThat(row.getCell(FixedDepositConstants.STATUS_COL).getStringCellValue()).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { TemplatePopulateImportConstants.STATUS_APPROVAL_FAILED,
            TemplatePopulateImportConstants.STATUS_ACTIVATION_FAILED })
    void dateParseErrorPreservesTheRetryStepAndAccountId(String status) throws IOException {
        try (Workbook workbook = new HSSFWorkbook()) {
            Row row = createRow(workbook);
            row.createCell(FixedDepositConstants.STATUS_COL).setCellValue(status);
            row.createCell(FixedDepositConstants.SAVINGS_ID_COL).setCellValue(73);
            row.createCell(FixedDepositConstants.ACTIVATION_DATE_COL).setCellValue("invalid date");

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getErrorCount()).isOne();
            assertThat(row.getCell(FixedDepositConstants.STATUS_COL).getStringCellValue()).isEqualTo(status);
            assertThat(row.getCell(FixedDepositConstants.SAVINGS_ID_COL).getNumericCellValue()).isEqualTo(73);
            assertThat(row.getCell(FixedDepositConstants.FAILURE_REPORT_COL).getStringCellValue()).contains("invalid date");
        }
    }

    private static Row createRow(Workbook workbook) {
        workbook.createSheet(TemplatePopulateImportConstants.PRODUCT_SHEET_NAME);
        workbook.createSheet(TemplatePopulateImportConstants.STAFF_SHEET_NAME);
        workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
        Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.FIXED_DEPOSIT_SHEET_NAME);
        sheet.createRow(0).createCell(FixedDepositConstants.OFFICE_NAME_COL).setCellValue("Office");
        Row row = sheet.createRow(1);
        row.createCell(FixedDepositConstants.OFFICE_NAME_COL).setCellValue("Head Office");
        row.createCell(FixedDepositConstants.SUBMITTED_ON_DATE_COL).setCellValue("2024-01-15");
        return row;
    }
}
