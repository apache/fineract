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
package org.apache.fineract.infrastructure.bulkimport.importhandler.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.ClientPersonConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.service.ExternalIdFactory;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecks;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecksRepository;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableReadService;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ClientPersonImportHandlerDatatablesTest {

    private final PortfolioCommandSourceWritePlatformService commandService = mock(PortfolioCommandSourceWritePlatformService.class);
    private final ExternalIdFactory externalIdFactory = mock(ExternalIdFactory.class);
    private final EntityDatatableChecksRepository checks = mock(EntityDatatableChecksRepository.class);
    private final DatatableReadService datatableReadService = mock(DatatableReadService.class);
    private final ClientPersonImportHandler handler = new ClientPersonImportHandler(commandService, externalIdFactory,
            new ClientDatatableImportService(checks, datatableReadService));

    @Test
    void theFilledInDatatableIsSentWithTheClientAndABlankOneIsLeftToTheServerCheck() throws IOException {
        when(externalIdFactory.create(any())).thenReturn(ExternalId.empty());
        EntityDatatableChecks check = mock(EntityDatatableChecks.class);
        when(check.getDatatableName()).thenReturn("dt_extra");
        when(checks.findByEntityAndStatusAndSubtype("m_client", 100, "Person")).thenReturn(List.of(check));
        when(datatableReadService.retrieveDatatable("dt_extra")).thenReturn(DatatableData.create("m_client", "dt_extra", "Person",
                List.of(ResultsetColumnHeaderData.detailed("client_id", "int", null, false, true, List.of(), null, false, false,
                        DatabaseType.POSTGRESQL),
                        ResultsetColumnHeaderData.detailed("note", "varchar", 50L, false, false, List.of(), null, false, false,
                                DatabaseType.POSTGRESQL))));
        try (Workbook workbook = new HSSFWorkbook()) {
            Row office = workbook.createSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME).createRow(0);
            office.createCell(0).setCellValue(1);
            office.createCell(1).setCellValue("Head Office");
            Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.CLIENT_PERSON_SHEET_NAME);
            Row header = sheet.createRow(0);
            header.createCell(ClientPersonConstants.FIRST_NAME_COL).setCellValue("First Name*");
            header.createCell(ClientPersonConstants.DATATABLE_START_COL).setCellValue("dt_extra.note*");
            addClient(sheet, 1).createCell(ClientPersonConstants.DATATABLE_START_COL).setCellValue("Preferred");
            addClient(sheet, 2);

            Count count = handler.process(workbook, "en", "dd MMMM yyyy");

            assertThat(count.getSuccessCount()).isEqualTo(2);
            ArgumentCaptor<CommandWrapper> commands = ArgumentCaptor.forClass(CommandWrapper.class);
            verify(commandService, times(2)).logCommandSource(commands.capture());
            JsonObject first = JsonParser.parseString(commands.getAllValues().get(0).getJson()).getAsJsonObject();
            JsonObject datatable = first.getAsJsonArray("datatables").get(0).getAsJsonObject();
            assertThat(datatable.get("registeredTableName").getAsString()).isEqualTo("dt_extra");
            assertThat(datatable.getAsJsonObject("data").get("note").getAsString()).isEqualTo("Preferred");
            JsonObject second = JsonParser.parseString(commands.getAllValues().get(1).getJson()).getAsJsonObject();
            assertThat(second.has("datatables")).isFalse();
        }
    }

    private static Row addClient(final Sheet sheet, final int rowIndex) {
        Row row = sheet.createRow(rowIndex);
        row.createCell(ClientPersonConstants.FIRST_NAME_COL).setCellValue("First " + rowIndex);
        row.createCell(ClientPersonConstants.LAST_NAME_COL).setCellValue("Last " + rowIndex);
        row.createCell(ClientPersonConstants.OFFICE_NAME_COL).setCellValue("Head Office");
        row.createCell(ClientPersonConstants.ACTIVE_COL).setCellValue(true);
        row.createCell(ClientPersonConstants.SUBMITTED_ON_COL).setCellValue(LocalDate.of(2024, 1, 15));
        row.createCell(ClientPersonConstants.ACTIVATION_DATE_COL).setCellValue(LocalDate.of(2024, 1, 15));
        return row;
    }
}
