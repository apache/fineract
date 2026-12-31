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
package org.apache.fineract.infrastructure.bulkimport.importhandler.sharedaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.io.IOException;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.SharedAccountsConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SharedAccountImportHandlerStatusHeaderTest {

    private static final int HEADER_ROW_INDEX = TemplatePopulateImportConstants.ROWHEADER_INDEX;
    private static final int ROW_501_INDEX = TemplatePopulateImportConstants.ROW_HEADER_HEIGHT;
    private static final String CLIENT_NAME = "Client One";
    private static final String PRODUCT_NAME = "Share Product";

    @Mock
    private PortfolioCommandSourceWritePlatformService commandService;

    @InjectMocks
    private SharedAccountImportHandler handler;

    @Test
    void writesStatusHeaderToFirstRowAndPreservesRow501ImportedStatus() throws IOException {
        when(commandService.logCommandSource(any(CommandWrapper.class))).thenReturn(CommandProcessingResult.empty());

        try (Workbook workbook = createWorkbookWithRows(ROW_501_INDEX)) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(ROW_501_INDEX);
            assertThat(count.getErrorCount()).isZero();
            assertThat(statusCellValue(sheet, HEADER_ROW_INDEX))
                    .isEqualTo(TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
            assertThat(sheet.getRow(HEADER_ROW_INDEX).getCell(SharedAccountsConstants.CLIENT_NAME_COL).getStringCellValue())
                    .isEqualTo("Client Name *");
            assertThat(statusCellValue(sheet, ROW_501_INDEX))
                    .isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        }
    }

    @Test
    void preservesFailureMessageOnRow501() throws IOException {
        when(commandService.logCommandSource(any(CommandWrapper.class))).thenAnswer(invocation -> {
            CommandWrapper wrapper = invocation.getArgument(0);
            if (wrapper.getJson().contains("EXT-500")) {
                throw new IllegalArgumentException("Row 501 failed");
            }
            return CommandProcessingResult.empty();
        });

        try (Workbook workbook = createWorkbookWithRows(ROW_501_INDEX)) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(ROW_501_INDEX - 1);
            assertThat(count.getErrorCount()).isOne();
            assertThat(statusCellValue(sheet, HEADER_ROW_INDEX))
                    .isEqualTo(TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
            assertThat(statusCellValue(sheet, ROW_501_INDEX)).isEqualTo("Row 501 failed");
        }
    }

    @Test
    void writesStatusHeaderWhenSheetHasFewerThan501Rows() throws IOException {
        when(commandService.logCommandSource(any(CommandWrapper.class))).thenReturn(CommandProcessingResult.empty());

        try (Workbook workbook = createWorkbookWithRows(1)) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isOne();
            assertThat(count.getErrorCount()).isZero();
            assertThat(statusCellValue(sheet, HEADER_ROW_INDEX))
                    .isEqualTo(TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
            assertThat(statusCellValue(sheet, 1)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        }
    }

    private static Workbook createWorkbookWithRows(final int rowCount) {
        Workbook workbook = new HSSFWorkbook();

        Sheet clients = workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
        Row clientRow = clients.createRow(1);
        clientRow.createCell(0).setCellValue(CLIENT_NAME);
        clientRow.createCell(1).setCellValue(1);

        Sheet products = workbook.createSheet(TemplatePopulateImportConstants.SHARED_PRODUCTS_SHEET_NAME);
        Row productRow = products.createRow(1);
        productRow.createCell(0).setCellValue(2);
        productRow.createCell(1).setCellValue(PRODUCT_NAME);

        Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);
        Row headerRow = sheet.createRow(HEADER_ROW_INDEX);
        headerRow.createCell(SharedAccountsConstants.CLIENT_NAME_COL).setCellValue("Client Name *");

        for (int rowIndex = 1; rowIndex <= rowCount; rowIndex++) {
            Row row = sheet.createRow(rowIndex);
            row.createCell(SharedAccountsConstants.CLIENT_NAME_COL).setCellValue(CLIENT_NAME);
            row.createCell(SharedAccountsConstants.PRODUCT_COL).setCellValue(PRODUCT_NAME);
            row.createCell(SharedAccountsConstants.EXTERNAL_ID_COL).setCellValue("EXT-" + rowIndex);
            row.createCell(SharedAccountsConstants.TOTAL_NO_SHARES_COL).setCellValue(10);
        }

        return workbook;
    }

    private static String statusCellValue(final Sheet sheet, final int rowIndex) {
        return sheet.getRow(rowIndex).getCell(SharedAccountsConstants.STATUS_COL).getStringCellValue();
    }
}
