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
package org.apache.fineract.infrastructure.bulkimport.importhandler.loan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Optional;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.ChargeConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.LoanConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleTransactionProcessorFactory;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProduct;
import org.apache.fineract.portfolio.loanproduct.domain.LoanProductRepository;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class LoanImportHandlerChargeTest {

    private static final String FLAT = "Flat";
    private static final String PERCENT = "% Amount";
    private static final String DUE_DATE = "Specified due date";
    private static final String DISBURSEMENT = "Disbursement";

    private final PortfolioCommandSourceWritePlatformService commands = mock(PortfolioCommandSourceWritePlatformService.class);
    private final LoanProductRepository loanProducts = mock(LoanProductRepository.class);
    private final LoanImportHandler handler = new LoanImportHandler(commands, mock(LoanRepaymentScheduleTransactionProcessorFactory.class),
            loanProducts);

    @Test
    void flatChargeDueOnADateSendsTheFlatAmount() throws IOException {
        JsonArray charges = importLoan(FLAT, DUE_DATE, 50);

        assertThat(amount(charges, 0)).isEqualByComparingTo("50");
        assertThat(amount(charges, 1)).isEqualByComparingTo("50");
    }

    @Test
    void flatChargeOnDisbursementSendsTheFlatAmount() throws IOException {
        JsonArray charges = importLoan(FLAT, DISBURSEMENT, 50);

        assertThat(amount(charges, 0)).isEqualByComparingTo("50");
        assertThat(amount(charges, 1)).isEqualByComparingTo("50");
    }

    @Test
    void percentageChargeDueOnADateSendsThePercentage() throws IOException {
        JsonArray charges = importLoan(PERCENT, DUE_DATE, 5);

        assertThat(amount(charges, 0)).isEqualByComparingTo("5");
        assertThat(amount(charges, 1)).isEqualByComparingTo("5");
    }

    @Test
    void percentageChargeOnDisbursementSendsThePercentage() throws IOException {
        JsonArray charges = importLoan(PERCENT, DISBURSEMENT, 5);

        assertThat(amount(charges, 0)).isEqualByComparingTo("5");
        assertThat(amount(charges, 1)).isEqualByComparingTo("5");
    }

    // Imports one loan of 10,000 that has the same charge in both slots, and returns the charges sent to the server.
    private JsonArray importLoan(String amountType, String timeType, double amount) throws IOException {
        LoanProduct product = mock(LoanProduct.class);
        when(product.getTransactionProcessingStrategyCode()).thenReturn("mifos-standard-strategy");
        when(loanProducts.findById(any())).thenReturn(Optional.of(product));
        CommandProcessingResult result = mock(CommandProcessingResult.class);
        when(result.getLoanId()).thenReturn(1L);
        when(commands.logCommandSource(any(CommandWrapper.class))).thenReturn(result);

        try (Workbook workbook = new HSSFWorkbook()) {
            Row loan = createSheets(workbook, amountType, timeType);
            loan.createCell(LoanConstants.CHARGE_NAME_1).setCellValue("Fee");
            loan.createCell(LoanConstants.CHARGE_AMOUNT_1).setCellValue(amount);
            loan.createCell(LoanConstants.CHARGE_AMOUNT_TYPE_1).setCellValue(amountType);
            loan.createCell(LoanConstants.CHARGE_NAME_2).setCellValue("Fee");
            loan.createCell(LoanConstants.CHARGE_AMOUNT_2).setCellValue(amount);
            loan.createCell(LoanConstants.CHARGE_AMOUNT_TYPE_2).setCellValue(amountType);

            handler.process(workbook, "en", "dd MMMM yyyy");
        }

        ArgumentCaptor<CommandWrapper> sent = ArgumentCaptor.forClass(CommandWrapper.class);
        verify(commands).logCommandSource(sent.capture());
        return JsonParser.parseString(sent.getValue().getJson()).getAsJsonObject().getAsJsonArray("charges");
    }

    private static Row createSheets(Workbook workbook, String amountType, String timeType) {
        workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
        workbook.createSheet(TemplatePopulateImportConstants.STAFF_SHEET_NAME);
        workbook.createSheet(TemplatePopulateImportConstants.EXTRAS_SHEET_NAME);
        Sheet products = workbook.createSheet(TemplatePopulateImportConstants.PRODUCT_SHEET_NAME);
        Row product = products.createRow(1);
        product.createCell(0).setCellValue(3);
        product.createCell(1).setCellValue("Product");
        Row charge = workbook.createSheet(TemplatePopulateImportConstants.CHARGE_SHEET_NAME).createRow(1);
        charge.createCell(0).setCellValue(7);
        charge.createCell(ChargeConstants.CHARGE_NAME_COL).setCellValue("Fee");
        charge.createCell(ChargeConstants.CHARGE_CALCULATION_TYPE_COL).setCellValue(amountType);
        charge.createCell(ChargeConstants.CHARGE_TIME_TYPE_COL).setCellValue(timeType);

        Sheet loans = workbook.createSheet(TemplatePopulateImportConstants.LOANS_SHEET_NAME);
        loans.createRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        Row loan = loans.createRow(1);
        loan.createCell(0).setCellValue("Office");
        loan.createCell(LoanConstants.LOAN_TYPE_COL).setCellValue("Individual");
        loan.createCell(LoanConstants.CLIENT_NAME_COL).setCellValue("Client");
        loan.createCell(LoanConstants.PRODUCT_COL).setCellValue("Product");
        loan.createCell(LoanConstants.PRINCIPAL_COL).setCellValue(10000);
        return loan;
    }

    private static BigDecimal amount(JsonArray charges, int index) {
        return charges.get(index).getAsJsonObject().get("amount").getAsBigDecimal();
    }
}
