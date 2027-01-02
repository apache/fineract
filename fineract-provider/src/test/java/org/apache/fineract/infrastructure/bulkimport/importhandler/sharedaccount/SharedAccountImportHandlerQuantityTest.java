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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.SharedAccountsConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SharedAccountImportHandlerQuantityTest {

    @Mock
    private PortfolioCommandSourceWritePlatformService commands;

    private static final String INVALID_QUANTITY = "Total No. of Shares must be a whole number between -2147483648 and 2147483647";

    @Test
    void numericFractionAndOverflowFailOnlyTheirRows() throws IOException {
        assertInvalidRows(List.of(c -> c.setCellValue(12.9), c -> c.setCellValue(2147483648d), c -> c.setCellValue(-2147483649d)));
    }

    @Test
    void formulaFractionAndOverflowFailOnlyTheirRows() throws IOException {
        assertInvalidRows(List.of(c -> c.setCellFormula("129/10"), c -> c.setCellFormula("2147483647+1"),
                c -> c.setCellFormula("-2147483648-1"), c -> c.setCellFormula("\"12.9\"")));
    }

    @Test
    void invalidTextQuantitiesFailOnlyTheirRows() throws IOException {
        assertInvalidRows(List.of(c -> c.setCellValue("12.9"), c -> c.setCellValue("2147483648"), c -> c.setCellValue("-2147483649")));
    }

    @Test
    void wholeNumericFormulaAndTextValuesKeepTheirExactQuantity() throws IOException {
        try (Workbook workbook = newWorkbook()) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);
            quantity(sheet, 1).setCellValue(12);
            quantity(sheet, 2).setCellFormula("13*2");
            quantity(sheet, 3).setCellValue(" 42 ");
            quantity(sheet, 4).setCellFormula("\"43\"");
            quantity(sheet, 5).setCellValue(Integer.MAX_VALUE);
            quantity(sheet, 6).setCellFormula("2147483647");
            quantity(sheet, 7).setCellValue(0);
            quantity(sheet, 8).setCellValue(-1);

            Count count = new SharedAccountImportHandler(commands).process(workbook, "en", "dd MMMM yyyy");

            assertEquals(8, count.getSuccessCount());
            assertEquals(0, count.getErrorCount());
            for (int index = 1; index <= 8; index++) {
                assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED, status(sheet, index));
            }
            // Zero and negative values retain the existing downstream domain-validation behavior.
            assertEquals(List.of(12, 26, 42, 43, Integer.MAX_VALUE, Integer.MAX_VALUE, 0, -1), quantities(commands, 8));
        }
    }

    private void assertInvalidRows(List<Consumer<Cell>> invalidValues) throws IOException {
        try (Workbook workbook = newWorkbook()) {
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);
            quantity(sheet, 1).setCellValue(11);
            int rowIndex = 2;
            for (Consumer<Cell> invalidValue : invalidValues) {
                invalidValue.accept(quantity(sheet, rowIndex++));
            }
            quantity(sheet, rowIndex).setCellValue(17);

            Count count = new SharedAccountImportHandler(commands).process(workbook, "en", "dd MMMM yyyy");

            assertEquals(2, count.getSuccessCount());
            assertEquals(invalidValues.size(), count.getErrorCount());
            assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED, status(sheet, 1));
            for (int index = 2; index < rowIndex; index++) {
                assertEquals(INVALID_QUANTITY, status(sheet, index));
            }
            assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED, status(sheet, rowIndex));
            assertEquals(List.of(11, 17), quantities(commands, 2));
        }
    }

    private static Workbook newWorkbook() {
        Workbook workbook = new XSSFWorkbook();
        Row client = workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME).createRow(1);
        client.createCell(0).setCellValue("Demo");
        client.createCell(1).setCellValue(1);
        Row product = workbook.createSheet(TemplatePopulateImportConstants.SHARED_PRODUCTS_SHEET_NAME).createRow(1);
        product.createCell(0).setCellValue(2);
        product.createCell(1).setCellValue("Equity");
        Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);
        Row header = sheet.createRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        header.createCell(SharedAccountsConstants.CLIENT_NAME_COL).setCellValue("Client Name");
        header.createCell(SharedAccountsConstants.TOTAL_NO_SHARES_COL).setCellValue("Total No. of Shares *");
        // A normal template includes this row. Leave the unrelated status-header fix to FINERACT-3832.
        sheet.createRow(TemplatePopulateImportConstants.ROW_HEADER_HEIGHT);
        return workbook;
    }

    private static Cell quantity(Sheet sheet, int rowIndex) {
        Row row = sheet.createRow(rowIndex);
        row.createCell(SharedAccountsConstants.CLIENT_NAME_COL).setCellValue("Demo");
        row.createCell(SharedAccountsConstants.PRODUCT_COL).setCellValue("Equity");
        row.createCell(SharedAccountsConstants.SUBMITTED_ON_COL).setCellValue("01 December 2026");
        row.createCell(SharedAccountsConstants.DEFAULT_SAVINGS_AC_COL).setCellValue(5);
        row.createCell(SharedAccountsConstants.APPLICATION_DATE_COL).setCellValue("01 December 2026");
        return row.createCell(SharedAccountsConstants.TOTAL_NO_SHARES_COL);
    }

    private static String status(Sheet sheet, int rowIndex) {
        return sheet.getRow(rowIndex).getCell(SharedAccountsConstants.STATUS_COL).getStringCellValue();
    }

    private static List<Integer> quantities(PortfolioCommandSourceWritePlatformService commands, int count) {
        ArgumentCaptor<CommandWrapper> captor = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands, times(count)).logCommandSource(captor.capture());
        return captor.getAllValues().stream()
                .map(command -> JsonParser.parseString(command.getJson()).getAsJsonObject().get("requestedShares").getAsInt()).toList();
    }
}
