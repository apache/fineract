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
import static org.mockito.Mockito.verify;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.SharedAccountsConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SharedAccountImportHandlerTest {

    @Mock
    private PortfolioCommandSourceWritePlatformService commandService;
    @Captor
    private ArgumentCaptor<CommandWrapper> command;
    @InjectMocks
    private SharedAccountImportHandler handler;

    @Test
    void importsAllThreeCharges() throws IOException {
        assertThat(importCharges(5.0, 7.0, 11.0)).containsExactly("101=5.0", "102=7.0", "103=11.0");
    }

    @Test
    void skipsThirdChargeWithoutAmount() throws IOException {
        assertThat(importCharges(5.0, 7.0, null)).containsExactly("101=5.0", "102=7.0");
    }

    @Test
    void skipsSecondChargeWithoutAmountAndKeepsTheThird() throws IOException {
        assertThat(importCharges(5.0, null, 11.0)).containsExactly("101=5.0", "103=11.0");
    }

    @Test
    void importsAccountWithoutCharges() throws IOException {
        assertThat(importCharges(null, null, null)).isEmpty();
    }

    @Test
    void keepsThirdChargeWhenTheSecondNameIsEmpty() throws IOException {
        assertThat(importNamedCharges(new String[] { "Joining fee", null, "Service fee" }, 5.0, null, 11.0)).containsExactly("101=5.0",
                "103=11.0");
    }

    @Test
    void keepsAnAmountOfZero() throws IOException {
        assertThat(importCharges(5.0, 7.0, 0.0)).containsExactly("101=5.0", "102=7.0", "103=0.0");
    }

    private List<String> importCharges(Double... amounts) throws IOException {
        return importNamedCharges(new String[] { "Joining fee", "Card fee", "Service fee" }, amounts);
    }

    private List<String> importNamedCharges(String[] names, Double... amounts) throws IOException {
        try (Workbook workbook = new HSSFWorkbook()) {
            workbook.createSheet(TemplatePopulateImportConstants.CLIENT_SHEET_NAME);
            createProductSheet(workbook);
            Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.SHARED_ACCOUNTS_SHEET_NAME);
            sheet.createRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
            // The handler writes the status header to this row, which always exists in the template
            sheet.createRow(TemplatePopulateImportConstants.ROW_HEADER_HEIGHT);

            Row row = sheet.createRow(1);
            row.createCell(SharedAccountsConstants.CLIENT_NAME_COL).setCellValue("Test Client(1)");
            row.createCell(SharedAccountsConstants.PRODUCT_COL).setCellValue("Test_Shares");
            for (int i = 0; i < 3; i++) {
                int nameColumn = SharedAccountsConstants.CHARGES_NAME_1_COL + 2 * i;
                if (names[i] != null) {
                    row.createCell(nameColumn).setCellValue(names[i]);
                }
                if (amounts[i] != null) {
                    row.createCell(nameColumn + 1).setCellValue(amounts[i]);
                }
            }

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(1);
            assertThat(count.getErrorCount()).isZero();
        }
        verify(commandService).logCommandSource(command.capture());
        return readCharges(command.getValue().getJson());
    }

    private static void createProductSheet(Workbook workbook) {
        Row row = workbook.createSheet(TemplatePopulateImportConstants.SHARED_PRODUCTS_SHEET_NAME).createRow(1);
        row.createCell(0).setCellValue(1);
        row.createCell(1).setCellValue("Test_Shares");
        // Each charge has its id in the column before its name
        row.createCell(7).setCellValue(101);
        row.createCell(8).setCellValue("Joining fee");
        row.createCell(9).setCellValue(102);
        row.createCell(10).setCellValue("Card fee");
        row.createCell(11).setCellValue(103);
        row.createCell(12).setCellValue("Service fee");
    }

    private static List<String> readCharges(String json) {
        JsonArray charges = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("charges");
        List<String> result = new ArrayList<>();
        for (JsonElement element : charges) {
            JsonObject charge = element.getAsJsonObject();
            result.add(charge.get("chargeId").getAsLong() + "=" + charge.get("amount").getAsDouble());
        }
        return result;
    }
}
