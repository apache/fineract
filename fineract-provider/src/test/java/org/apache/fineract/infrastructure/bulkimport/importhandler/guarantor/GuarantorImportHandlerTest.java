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
import static org.mockito.Mockito.verify;

import java.io.IOException;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.GuarantorConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GuarantorImportHandlerTest {

    @Mock
    private PortfolioCommandSourceWritePlatformService commandService;

    @Test
    void invalidLoanIdDoesNotStopNextRow() throws IOException {
        GuarantorImportHandler handler = new GuarantorImportHandler(commandService);
        try (Workbook workbook = new HSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.GUARANTOR_SHEET_NAME);
            workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
            sheet.createRow(0).createCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue("Loan Account No");

            Row invalidRow = sheet.createRow(1);
            invalidRow.createCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue("oops-Loan");
            Row validRow = sheet.createRow(2);
            validRow.createCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue("42-Loan");
            validRow.createCell(GuarantorConstants.GUARANTO_TYPE_COL).setCellValue(TemplatePopulateImportConstants.GUARANTOR_EXTERNAL);
            validRow.createCell(GuarantorConstants.FIRST_NAME_COL).setCellValue("Jamie");
            validRow.createCell(GuarantorConstants.LAST_NAME_COL).setCellValue("Example");

            Count result = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(result.getSuccessCount()).isEqualTo(1);
            assertThat(result.getErrorCount()).isEqualTo(1);
            assertThat(invalidRow.getCell(GuarantorConstants.STATUS_COL).getStringCellValue())
                    .isEqualTo("A number in this row is empty or not a number");
            assertThat(validRow.getCell(GuarantorConstants.STATUS_COL).getStringCellValue())
                    .isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

            ArgumentCaptor<CommandWrapper> command = ArgumentCaptor.forClass(CommandWrapper.class);
            verify(commandService).logCommandSource(command.capture());
            assertThat(command.getValue().getLoanId()).isEqualTo(42L);
        }
    }
}
