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
package org.apache.fineract.infrastructure.bulkimport.importhandler.loanrepayment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

import java.io.IOException;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.LoanRepaymentConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformService;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LoanRepaymentImportHandlerTest {

    @Mock
    private PortfolioCommandSourceWritePlatformService commandService;
    @Mock
    private LoanReadPlatformService loanReadPlatformService;
    @Captor
    private ArgumentCaptor<CommandWrapper> command;

    private LoanRepaymentImportHandler handler;

    @BeforeEach
    void setUp() {
        handler = new LoanRepaymentImportHandler(commandService, loanReadPlatformService);
        lenient().when(loanReadPlatformService.retrieveLoanIdByAccountNumber("100")).thenReturn(7L);
        lenient().when(loanReadPlatformService.retrieveLoanIdByAccountNumber("100-5")).thenReturn(42L);
        lenient().when(loanReadPlatformService.retrieveLoanIdByAccountNumber("100-Active")).thenReturn(99L);
    }

    @Test
    void fullTemplateFindsLoanByPlainAccountNumber() throws IOException {
        assertThat(importFromFullTemplate("100-Active")).isEqualTo(7L);
    }

    @Test
    void fullTemplateFindsLoanWhenAccountNumberHasHyphen() throws IOException {
        assertThat(importFromFullTemplate("100-5-Active")).isEqualTo(42L);
    }

    @Test
    void fullTemplateFindsLoanWhenStatusHasSeveralWords() throws IOException {
        assertThat(importFromFullTemplate("100-5-Closed (obligations met)")).isEqualTo(42L);
    }

    @Test
    void fullTemplateRemovesOnlyTheLastStatus() throws IOException {
        assertThat(importFromFullTemplate("100-Active-Active")).isEqualTo(99L);
    }

    @Test
    void leanTemplateFindsLoanWhenAccountNumberHasHyphen() throws IOException {
        assertThat(importFromLeanTemplate("100-5")).isEqualTo(42L);
    }

    @Test
    void leanTemplateFindsLoanWhenAccountNumberEndsWithStatusName() throws IOException {
        assertThat(importFromLeanTemplate("100-Active")).isEqualTo(99L);
    }

    @Test
    void leanTemplateDoesNotUseShorterAccountNumberWhenLoanIsUnknown() throws IOException {
        assertThat(importFromLeanTemplate("100-Approved")).isNotEqualTo(7L);
    }

    private Long importFromFullTemplate(String loanAccount) throws IOException {
        try (Workbook workbook = new HSSFWorkbook()) {
            workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
            return importRepayment(workbook, loanAccount);
        }
    }

    private Long importFromLeanTemplate(String loanAccount) throws IOException {
        try (Workbook workbook = new HSSFWorkbook()) {
            return importRepayment(workbook, loanAccount);
        }
    }

    private Long importRepayment(Workbook workbook, String loanAccount) {
        Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.LOAN_REPAYMENT_SHEET_NAME);
        workbook.createSheet(TemplatePopulateImportConstants.EXTRAS_SHEET_NAME);
        sheet.createRow(0).createCell(LoanRepaymentConstants.AMOUNT_COL).setCellValue("Amount Repaid");

        Row row = sheet.createRow(1);
        row.createCell(LoanRepaymentConstants.LOAN_ACCOUNT_NO_COL).setCellValue(loanAccount);
        row.createCell(LoanRepaymentConstants.AMOUNT_COL).setCellValue(500);

        handler.process(workbook, "en", "dd MMMM yyyy");

        verify(commandService).logCommandSource(command.capture());
        return command.getValue().getLoanId();
    }
}
