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
package org.apache.fineract.infrastructure.bulkimport.importhandler.guarantor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.Map;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.GuarantorConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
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
class GuarantorImportAccountNumberTest {

    @Mock
    private PortfolioCommandSourceWritePlatformService commandService;
    @Mock
    private LoanReadPlatformService loanReadPlatformService;
    @Captor
    private ArgumentCaptor<CommandWrapper> command;

    private GuarantorImportHandler handler;

    @BeforeEach
    void setUp() {
        handler = new GuarantorImportHandler(commandService, loanReadPlatformService);
    }

    @Test
    void importsGuarantorWhenAccountNumberHasLetters() throws IOException {
        when(loanReadPlatformService.retrieveLoanIdByAccountNumber("LN7001")).thenReturn(42L);

        Count result = importGuarantor("LN7001-Active");

        assertThat(result.getSuccessCount()).isEqualTo(1);
        assertThat(result.getErrorCount()).isZero();
        verify(commandService).logCommandSource(command.capture());
        assertThat(command.getValue().getLoanId()).isEqualTo(42L);
    }

    @Test
    void doesNotUseAccountNumberAsLoanId() throws IOException {
        when(loanReadPlatformService.retrieveLoanIdByAccountNumber("57")).thenReturn(42L);

        importGuarantor("57-Active");

        verify(commandService).logCommandSource(command.capture());
        assertThat(command.getValue().getLoanId()).isEqualTo(42L);
    }

    @Test
    void rejectsUnknownAccountNumber() throws IOException {
        when(loanReadPlatformService.retrieveLoanIdByAccountNumber("LN9999")).thenReturn(null);

        Count result = importGuarantor("LN9999-Active");

        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isEqualTo(1);
        verifyNoInteractions(commandService);
    }

    @Test
    void importsGuarantorForTheFullAccountWhenItsPrefixIsAlsoAnAccount() throws IOException {
        givenLoans(Map.of("LN", 7L, "LN-7001", 42L));

        Count result = importGuarantor("LN-7001-Active");

        assertThat(result.getSuccessCount()).isEqualTo(1);
        assertThat(result.getErrorCount()).isZero();
        verify(commandService).logCommandSource(command.capture());
        assertThat(command.getValue().getLoanId()).isEqualTo(42L);
        verify(loanReadPlatformService).retrieveLoanIdByAccountNumber("LN-7001");
    }

    @Test
    void importsHyphenatedAccountWhenItsPrefixIsUnknown() throws IOException {
        givenLoans(Map.of("LN-7001", 42L));

        Count result = importGuarantor("LN-7001-Active");

        assertThat(result.getErrorCount()).isZero();
        assertThat(result.getSuccessCount()).isEqualTo(1);
        verify(commandService).logCommandSource(command.capture());
        assertThat(command.getValue().getLoanId()).isEqualTo(42L);
    }

    @Test
    void rejectsUnknownHyphenatedAccountEvenWhenItsPrefixExists() throws IOException {
        givenLoans(Map.of("LN", 7L));

        Count result = importGuarantor("LN-7001-Active");

        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isEqualTo(1);
        verifyNoInteractions(commandService);
    }

    private void givenLoans(Map<String, Long> loans) {
        when(loanReadPlatformService.retrieveLoanIdByAccountNumber(anyString()))
                .thenAnswer(call -> loans.get(call.getArgument(0, String.class)));
    }

    private Count importGuarantor(String loanAccount) throws IOException {
        try (Workbook workbook = new HSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.GUARANTOR_SHEET_NAME);
            workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
            sheet.createRow(0).createCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue("Loan Account No");

            Row row = sheet.createRow(1);
            row.createCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue(loanAccount);
            row.createCell(GuarantorConstants.GUARANTO_TYPE_COL).setCellValue(TemplatePopulateImportConstants.GUARANTOR_EXTERNAL);
            row.createCell(GuarantorConstants.FIRST_NAME_COL).setCellValue("Asha");
            row.createCell(GuarantorConstants.LAST_NAME_COL).setCellValue("Patil");

            return handler.process(workbook, "en", "dd MMMM yyyy");
        }
    }
}
