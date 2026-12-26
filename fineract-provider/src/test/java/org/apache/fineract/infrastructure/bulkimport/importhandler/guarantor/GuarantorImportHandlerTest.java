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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.time.LocalDate;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.GuarantorConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.portfolio.loanaccount.service.LoanReadPlatformService;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GuarantorImportHandlerTest {

    private static final String INVALID_NUMBER = "A number in this row is empty or not a number";
    private static final String LOAN_NOT_FOUND = "Loan with account ID oops does not exist";

    @Mock
    private PortfolioCommandSourceWritePlatformService commandService;
    @Mock
    private LoanReadPlatformService loanReadPlatformService;
    @Captor
    private ArgumentCaptor<CommandWrapper> command;

    private GuarantorImportHandler handler;
    private Workbook workbook;
    private Sheet sheet;
    private Sheet clients;

    @BeforeEach
    void setUp() {
        handler = new GuarantorImportHandler(commandService, loanReadPlatformService);
        lenient().when(loanReadPlatformService.retrieveLoanIdByAccountNumber("41")).thenReturn(41L);
        lenient().when(loanReadPlatformService.retrieveLoanIdByAccountNumber("42")).thenReturn(42L);
        lenient().when(loanReadPlatformService.retrieveLoanIdByAccountNumber("oops")).thenReturn(null);
        workbook = new HSSFWorkbook();
        sheet = workbook.createSheet(TemplatePopulateImportConstants.GUARANTOR_SHEET_NAME);
        clients = workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
        sheet.createRow(0).createCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue("Loan Account No");
    }

    @AfterEach
    void tearDown() throws IOException {
        workbook.close();
    }

    @Test
    void headerOnlyWorkbookProducesAnEmptyReport() {
        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isZero();
        assertThat(status(sheet.getRow(0))).isEqualTo(TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);
        verifyNoInteractions(commandService);
    }

    @Test
    void importsExternalGuarantorWithPersonalDetailsAndRelationship() {
        Row row = addExternalGuarantor(1, "42-Loan");
        row.createCell(GuarantorConstants.CLIENT_RELATIONSHIP_TYPE_COL).setCellValue("Sibling-17");
        row.createCell(GuarantorConstants.ADDRESS_LINE_1_COL).setCellValue("12 Main Street");
        row.createCell(GuarantorConstants.ADDRESS_LINE_2_COL).setCellValue("Unit 4");
        row.createCell(GuarantorConstants.CITY_COL).setCellValue("London");
        row.createCell(GuarantorConstants.ZIP_COL).setCellValue("01234");
        row.createCell(GuarantorConstants.DOB_COL).setCellValue(LocalDate.of(1990, 5, 12));

        Count result = handler.process(workbook, "en", "dd/MM/yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();
        assertThat(status(row)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        verify(commandService).logCommandSource(command.capture());
        assertThat(command.getValue().getLoanId()).isEqualTo(42L);
        JsonObject payload = payloadOf(command.getValue());
        assertThat(payload.get("guarantorTypeId").getAsInt()).isEqualTo(3);
        assertThat(payload.get("clientRelationshipTypeId").getAsInt()).isEqualTo(17);
        assertThat(payload.get("firstname").getAsString()).isEqualTo("Jamie");
        assertThat(payload.get("lastname").getAsString()).isEqualTo("Example");
        assertThat(payload.get("addressLine1").getAsString()).isEqualTo("12 Main Street");
        assertThat(payload.get("addressLine2").getAsString()).isEqualTo("Unit 4");
        assertThat(payload.get("city").getAsString()).isEqualTo("London");
        assertThat(payload.get("zip").getAsString()).isEqualTo("01234");
        assertThat(payload.get("dob").getAsString()).isEqualTo("12/05/1990");
        assertThat(payload.get("dateFormat").getAsString()).isEqualTo("dd/MM/yyyy");
        assertThat(payload.has("status")).isFalse();
    }

    @ParameterizedTest
    @CsvSource({ "Internal, 1", "Group, 4" })
    void importsClientAndFundingDetails(String type, int typeId) {
        Row client = clients.createRow(1);
        client.createCell(1).setCellValue("Alex Example(73)");
        client.createCell(2).setCellValue(73);
        Row row = addGuarantor(1, "42-Loan", type);
        row.createCell(GuarantorConstants.ENTITY_ID_COL).setCellValue("Alex Example(73)");
        row.createCell(GuarantorConstants.SAVINGS_ID_COL).setCellValue(85);
        row.createCell(GuarantorConstants.AMOUNT).setCellValue(123.45);

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();
        verify(commandService).logCommandSource(command.capture());
        JsonObject payload = payloadOf(command.getValue());
        assertThat(payload.get("guarantorTypeId").getAsInt()).isEqualTo(typeId);
        assertThat(payload.get("entityId").getAsLong()).isEqualTo(73L);
        assertThat(payload.get("savingsId").getAsInt()).isEqualTo(85);
        assertThat(payload.get("amount").getAsBigDecimal()).isEqualByComparingTo("123.45");
    }

    @Test
    void importsBothGuarantorsForTheSameLoan() {
        Row first = addExternalGuarantor(1, "42-Loan");
        Row second = addExternalGuarantor(2, "42-Loan");
        first.getCell(GuarantorConstants.FIRST_NAME_COL).setCellValue("Alex");
        second.getCell(GuarantorConstants.FIRST_NAME_COL).setCellValue("Taylor");

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isEqualTo(2);
        assertThat(result.getErrorCount()).isZero();
        assertThat(status(first)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        assertThat(status(second)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        verify(commandService, times(2)).logCommandSource(command.capture());
        assertThat(command.getAllValues()).extracting(CommandWrapper::getLoanId).containsExactly(42L, 42L);
        assertThat(command.getAllValues()).extracting(request -> payloadOf(request).get("firstname").getAsString()).containsExactly("Alex",
                "Taylor");
    }

    @Test
    void unknownLoanAccountDoesNotStopNextRow() {
        Row invalidRow = addExternalGuarantor(1, "oops-Loan");
        Row validRow = addExternalGuarantor(2, "42-Loan");

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isOne();
        assertThat(status(invalidRow)).isEqualTo(LOAN_NOT_FOUND);
        assertThat(status(validRow)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        verify(commandService).logCommandSource(command.capture());
        assertThat(command.getValue().getLoanId()).isEqualTo(42L);
    }

    @ParameterizedTest
    @ValueSource(strings = { "Coworker-17", "Co-worker-17" })
    void importsRelationshipIdFromDropdown(String relationship) {
        Row row = addExternalGuarantor(1, "42-Loan");
        row.createCell(GuarantorConstants.CLIENT_RELATIONSHIP_TYPE_COL).setCellValue(relationship);

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(status(row)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();
        verify(commandService).logCommandSource(command.capture());
        assertThat(payloadOf(command.getValue()).get("clientRelationshipTypeId").getAsInt()).isEqualTo(17);
    }

    @Test
    void invalidRelationshipIdDoesNotSubmitACommand() {
        Row row = addExternalGuarantor(1, "42-Loan");
        row.createCell(GuarantorConstants.CLIENT_RELATIONSHIP_TYPE_COL).setCellValue("Sibling-invalid");

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isOne();
        assertThat(status(row)).isEqualTo(INVALID_NUMBER);
        verifyNoInteractions(commandService);
    }

    @Test
    void countsReadAndCommandErrorsAndContinuesWithTheNextLoan() {
        Row invalidRow = addExternalGuarantor(1, "oops-Loan");
        Row rejectedRow = addExternalGuarantor(2, "41-Loan");
        Row validRow = addExternalGuarantor(3, "42-Loan");
        when(commandService.logCommandSource(any(CommandWrapper.class))).thenThrow(new IllegalStateException("Loan is closed"))
                .thenReturn(CommandProcessingResult.empty());

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isEqualTo(2);
        assertThat(status(invalidRow)).isEqualTo(LOAN_NOT_FOUND);
        assertThat(status(rejectedRow)).isEqualTo("Loan is closed");
        assertThat(status(validRow)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        verify(commandService, times(2)).logCommandSource(command.capture());
        assertThat(command.getAllValues()).extracting(CommandWrapper::getLoanId).containsExactly(41L, 42L);
    }

    @Test
    void retryImportsOnlyTheCorrectedRow() {
        Row failedRow = addExternalGuarantor(1, "oops-Loan");
        Row importedRow = addExternalGuarantor(2, "42-Loan");
        handler.process(workbook, "en", "dd MMMM yyyy");
        failedRow.getCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue("41-Loan");

        Count retry = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(retry.getSuccessCount()).isOne();
        assertThat(retry.getErrorCount()).isZero();
        assertThat(status(failedRow)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        assertThat(status(importedRow)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        verify(commandService, times(2)).logCommandSource(command.capture());
        assertThat(command.getAllValues()).extracting(CommandWrapper::getLoanId).containsExactly(42L, 41L);
    }

    private Row addGuarantor(int index, String loan, String type) {
        Row row = sheet.createRow(index);
        row.createCell(GuarantorConstants.LOAN_ACCOUNT_NO_COL).setCellValue(loan);
        row.createCell(GuarantorConstants.GUARANTO_TYPE_COL).setCellValue(type);
        return row;
    }

    private Row addExternalGuarantor(int index, String loan) {
        Row row = addGuarantor(index, loan, TemplatePopulateImportConstants.GUARANTOR_EXTERNAL);
        row.createCell(GuarantorConstants.FIRST_NAME_COL).setCellValue("Jamie");
        row.createCell(GuarantorConstants.LAST_NAME_COL).setCellValue("Example");
        return row;
    }

    private static JsonObject payloadOf(CommandWrapper request) {
        return JsonParser.parseString(request.getJson()).getAsJsonObject();
    }

    private static String status(Row row) {
        return row.getCell(GuarantorConstants.STATUS_COL).getStringCellValue();
    }
}
