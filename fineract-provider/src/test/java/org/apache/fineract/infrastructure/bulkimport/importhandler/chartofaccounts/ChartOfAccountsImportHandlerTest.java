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
package org.apache.fineract.infrastructure.bulkimport.importhandler.chartofaccounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.ChartOfAccountsConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ChartOfAccountsImportHandlerTest {

    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final GLAccountRepositoryWrapper glAccounts = mock(GLAccountRepositoryWrapper.class);
    private final ChartOfAccountsImportHandler handler = new ChartOfAccountsImportHandler(commands, glAccounts);

    @BeforeEach
    void setup() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 30))));
        mockAccount("100001", 11L);
        mockAccount("300001", 12L);
        mockAccount("100002", 13L);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void preservesDecimalOpeningBalanceFromNumericAndFormulaCells() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = createSheet(workbook);
            Row debit = addAccount(sheet, 1, "ASSET", "100001");
            debit.createCell(ChartOfAccountsConstants.DEBIT_AMOUNT).setCellValue(123.45);
            debit.createCell(ChartOfAccountsConstants.CREDIT_AMOUNT).setCellFormula("\"\"");
            Row credit = addAccount(sheet, 2, "EQUITY", "300001");
            credit.createCell(ChartOfAccountsConstants.CREDIT_AMOUNT).setCellFormula("12345/100");
            addAccount(sheet, 3, "ASSET", "100002");

            assertOpeningBalance(workbook, new BigDecimal("123.45"));
        }
    }

    @Test
    void preservesWholeAmountsAndDoesNotTurnBlankCellsIntoZeroEntries() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = createSheet(workbook);
            Row debit = addAccount(sheet, 1, "ASSET", "100001");
            debit.createCell(ChartOfAccountsConstants.DEBIT_AMOUNT).setCellValue(123);
            debit.createCell(ChartOfAccountsConstants.CREDIT_AMOUNT).setBlank();
            Row credit = addAccount(sheet, 2, "EQUITY", "300001");
            credit.createCell(ChartOfAccountsConstants.CREDIT_AMOUNT).setCellFormula("123");
            addAccount(sheet, 3, "ASSET", "100002");

            assertOpeningBalance(workbook, new BigDecimal("123"));
        }
    }

    @Test
    void preservesDecimalStringsWithoutAnIntermediateDoubleConversion() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = createSheet(workbook);
            Row debit = addAccount(sheet, 1, "ASSET", "100001");
            debit.createCell(ChartOfAccountsConstants.DEBIT_AMOUNT).setCellValue("123456789012345.67");
            Row credit = addAccount(sheet, 2, "EQUITY", "300001");
            credit.createCell(ChartOfAccountsConstants.CREDIT_AMOUNT).setCellFormula("\"123456789012345.67\"");
            addAccount(sheet, 3, "ASSET", "100002");

            assertOpeningBalance(workbook, new BigDecimal("123456789012345.67"));
        }
    }

    private void assertOpeningBalance(Workbook workbook, BigDecimal expectedAmount) {
        Count count = handler.process(workbook, "en", "yyyy-MM-dd");
        assertThat(count.getErrorCount()).isZero();
        assertThat(count.getSuccessCount()).isEqualTo(4);
        ArgumentCaptor<CommandWrapper> captured = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands, times(4)).logCommandSource(captured.capture());
        List<CommandWrapper> requests = captured.getAllValues();
        assertThat(requests).extracting(CommandWrapper::getActionName).containsExactly("CREATE", "CREATE", "CREATE",
                "DEFINEOPENINGBALANCE");
        JsonObject openingBalance = JsonParser.parseString(requests.get(3).getJson()).getAsJsonObject();
        assertEntry(openingBalance.getAsJsonArray("debits"), 11L, expectedAmount);
        assertEntry(openingBalance.getAsJsonArray("credits"), 12L, expectedAmount);
    }

    private static void assertEntry(JsonArray entries, long glAccountId, BigDecimal expectedAmount) {
        assertThat(entries.size()).isEqualTo(1);
        JsonObject entry = entries.get(0).getAsJsonObject();
        assertThat(entry.get("glAccountId").getAsLong()).isEqualTo(glAccountId);
        assertThat(entry.get("amount").getAsBigDecimal()).isEqualByComparingTo(expectedAmount);
    }

    private void mockAccount(String glCode, long id) {
        GLAccount account = mock(GLAccount.class);
        when(account.getId()).thenReturn(id);
        when(glAccounts.findOneByGlCodeWithNotFoundDetection(glCode)).thenReturn(account);
    }

    private static Sheet createSheet(Workbook workbook) {
        Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.CHART_OF_ACCOUNTS_SHEET_NAME);
        sheet.createRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        return sheet;
    }

    private static Row addAccount(Sheet sheet, int index, String accountType, String glCode) {
        Row row = sheet.createRow(index);
        row.createCell(ChartOfAccountsConstants.ACCOUNT_TYPE_COL).setCellValue(accountType);
        row.createCell(ChartOfAccountsConstants.ACCOUNT_NAME_COL).setCellValue("GL " + glCode);
        row.createCell(ChartOfAccountsConstants.ACCOUNT_USAGE_COL).setCellValue("DETAIL");
        row.createCell(ChartOfAccountsConstants.MANUAL_ENTRIES_ALLOWED_COL).setCellValue(true);
        row.createCell(ChartOfAccountsConstants.GL_CODE_COL).setCellValue(glCode);
        row.createCell(ChartOfAccountsConstants.OFFICE_COL).setCellValue("Head Office");
        row.createCell(ChartOfAccountsConstants.OFFICE_COL_ID).setCellValue(1);
        row.createCell(ChartOfAccountsConstants.CURRENCY_CODE).setCellValue("USD");
        return row;
    }
}
