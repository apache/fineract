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
package org.apache.fineract.integrationtests.bulkimport.importhandler.savings;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.IntStream;
import org.apache.fineract.client.models.PostAccountNumberFormatsRequest;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TransactionConstants;
import org.apache.fineract.integrationtests.bulkimport.importhandler.BulkImportOutputTemplateHelper;
import org.apache.fineract.integrationtests.client.feign.FeignSavingsTestBase;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBulkImportHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRecurringDepositHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignRecurringDepositProductHelper;
import org.apache.fineract.integrationtests.client.feign.modules.DepositRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.DepositTestData;
import org.apache.fineract.integrationtests.client.feign.modules.SavingsTestData;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;

public class SavingsTransactionImportHandlerTest extends FeignSavingsTestBase {

    private static final String SAVINGS_PATH = "savingsaccounts/transactions";
    private static final String RECURRING_DEPOSIT_PATH = "recurringdepositaccounts/transactions";
    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String ACTIVATION_DATE = "01 March 2023";
    private static final long SAVINGS_ACCOUNT_TYPE = 3L;
    private static final long OFFICE_NAME_PREFIX = 1L;

    private final FeignBulkImportHelper bulkImportHelper = new FeignBulkImportHelper(fineractClient());

    @Test
    public void depositIsImportedIntoSavingsAccount() throws InterruptedException, IOException {
        Long savingsId = createSavingsAccount();

        assertThat(importDeposit(SAVINGS_PATH, savingsHelper.getSavingsDetails(savingsId).getAccountNo()))
                .isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()).isEqualByComparingTo("100");
    }

    @Test
    public void depositIsImportedIntoSavingsAccountWithPrefixedNumber() throws InterruptedException, IOException {
        Long accountNumberFormatId = ok(() -> fineractClient().accountNumberFormat().createAccountNumberFormat(
                new PostAccountNumberFormatsRequest().accountType(SAVINGS_ACCOUNT_TYPE).prefixType(OFFICE_NAME_PREFIX))).getResourceId();
        try {
            Long savingsId = createSavingsAccount();
            String accountNo = savingsHelper.getSavingsDetails(savingsId).getAccountNo();
            assertThat(accountNo).startsWith("Head Offic");

            assertThat(importDeposit(SAVINGS_PATH, accountNo)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

            assertThat(savingsHelper.getSavingsSummary(savingsId).getAccountBalance()).isEqualByComparingTo("100");
        } finally {
            ok(() -> fineractClient().accountNumberFormat().deleteAccountNumberFormat(accountNumberFormatId));
        }
    }

    @Test
    public void depositIsImportedIntoRecurringDepositAccount() throws InterruptedException, IOException {
        FeignRecurringDepositHelper recurringDepositHelper = new FeignRecurringDepositHelper(fineractClient());
        Long productId = new FeignRecurringDepositProductHelper(fineractClient()).createProduct(DepositRequestBuilders.withChart(
                DepositRequestBuilders.recurringDepositProduct().accountingRule(SavingsTestData.AccountingRule.NONE), ACTIVATION_DATE,
                "01 March 2033", DepositTestData.recurringChartSlabsFor("period"))).getResourceId();
        Long accountId = recurringDepositHelper.submitApplication(DepositRequestBuilders.recurringDepositAccount(createClient(), productId,
                ACTIVATION_DATE, ACTIVATION_DATE, DepositTestData.PreClosurePenalInterestOnType.WHOLE_TERM)).getSavingsId();
        recurringDepositHelper.approve(accountId, ACTIVATION_DATE);
        recurringDepositHelper.activate(accountId, ACTIVATION_DATE);

        assertThat(importDeposit(RECURRING_DEPOSIT_PATH, recurringDepositHelper.getAccount(accountId).getAccountNo()))
                .isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
    }

    private Long createSavingsAccount() {
        return createApproveActivateSavings(createClient(), createDefaultSavingsProduct().getResourceId(), ACTIVATION_DATE);
    }

    private String importDeposit(String path, String accountNo) throws InterruptedException, IOException {
        Workbook workbook = bulkImportHelper.downloadTemplate(path, Map.of("dateFormat", DATE_FORMAT));
        Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.SAVINGS_TRANSACTION_SHEET_NAME);
        Row offered = IntStream.rangeClosed(1, sheet.getLastRowNum()).mapToObj(sheet::getRow)
                .filter(row -> accountNo.equals(text(row, TransactionConstants.LOOKUP_ACCOUNT_NO_COL))).findFirst().orElseThrow();
        Row deposit = sheet.getRow(1);
        deposit.createCell(TransactionConstants.CLIENT_NAME_COL).setCellValue(text(offered, TransactionConstants.LOOKUP_CLIENT_NAME_COL));
        deposit.createCell(TransactionConstants.SAVINGS_ACCOUNT_NO_COL).setCellValue(accountNo);
        deposit.createCell(TransactionConstants.TRANSACTION_TYPE_COL).setCellValue("Deposit");
        deposit.createCell(TransactionConstants.AMOUNT_COL).setCellValue(100);
        deposit.createCell(TransactionConstants.TRANSACTION_DATE_COL).setCellValue(LocalDate.of(2023, 3, 2));
        deposit.createCell(TransactionConstants.PAYMENT_TYPE_COL).setCellValue(
                workbook.getSheet(TemplatePopulateImportConstants.EXTRAS_SHEET_NAME).getRow(1).getCell(3).getStringCellValue());

        Long importDocumentId = bulkImportHelper.uploadTemplate(path, Map.of(), workbook, "SavingsTransactions.xls", "en", DATE_FORMAT);
        Workbook output = BulkImportOutputTemplateHelper.waitForWorkbook(() -> bulkImportHelper.downloadOutputTemplate(importDocumentId),
                TemplatePopulateImportConstants.SAVINGS_TRANSACTION_SHEET_NAME, 1, TransactionConstants.STATUS_COL);

        return text(output.getSheet(TemplatePopulateImportConstants.SAVINGS_TRANSACTION_SHEET_NAME).getRow(1),
                TransactionConstants.STATUS_COL);
    }

    private static String text(Row row, int column) {
        return row.getCell(column) == null ? null : row.getCell(column).getStringCellValue();
    }
}
