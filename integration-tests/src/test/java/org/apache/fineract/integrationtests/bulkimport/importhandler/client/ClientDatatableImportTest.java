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
package org.apache.fineract.integrationtests.bulkimport.importhandler.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.PostColumnHeaderData;
import org.apache.fineract.client.models.PostDataTablesRequest;
import org.apache.fineract.infrastructure.bulkimport.constants.ClientEntityConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.ClientPersonConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.data.GlobalEntityType;
import org.apache.fineract.integrationtests.bulkimport.importhandler.BulkImportOutputTemplateHelper;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBulkImportHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCodeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignDatatableHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.fineract.integrationtests.common.organisation.EntityDatatableChecksHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.Test;

public class ClientDatatableImportTest extends FeignIntegrationTest {

    private static final String DATE_FORMAT = "dd MMMM yyyy";
    private static final String CLIENT_APP_TABLE_NAME = "m_client";
    private static final long STATUS_CREATE = 100L;

    private final FineractFeignClient fineractClient = FineractFeignClientHelper.getFineractFeignClient();
    private final FeignBulkImportHelper bulkImportHelper = new FeignBulkImportHelper(fineractClient);
    private final FeignDatatableHelper datatableHelper = new FeignDatatableHelper(fineractClient);
    private final FeignClientHelper clientHelper = new FeignClientHelper(fineractClient);
    private final FeignCodeHelper codeHelper = new FeignCodeHelper(fineractClient);
    private final List<Long> importedClients = new ArrayList<>();

    @Test
    void personClientsAreImportedWithTheirRequiredDatatable() throws IOException, InterruptedException {
        String datatable = createClientDatatable("PERSON", false,
                List.of(new PostColumnHeaderData().name("note").type("String").length(50L).mandatory(true),
                        new PostColumnHeaderData().name("visited_on").type("Date").mandatory(false),
                        new PostColumnHeaderData().name("vip").type("Boolean").mandatory(false)));
        Long checkId = EntityDatatableChecksHelper.createEntityDatatableCheck(CLIENT_APP_TABLE_NAME, datatable, STATUS_CREATE, null)
                .getResourceId();
        try {
            Workbook workbook = downloadTemplate(GlobalEntityType.CLIENTS_PERSON);
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CLIENT_PERSON_SHEET_NAME);
            String filledExternalId = addPerson(workbook, sheet, 1);
            String blankExternalId = addPerson(workbook, sheet, 2);
            Row filled = sheet.getRow(1);
            filled.createCell(column(sheet, datatable + ".note*")).setCellValue("Preferred");
            filled.createCell(column(sheet, datatable + ".visited_on")).setCellValue(LocalDate.of(2024, 1, 15));
            filled.createCell(column(sheet, datatable + ".vip")).setCellValue("True");

            List<String> statuses = importAndReadStatuses(workbook, GlobalEntityType.CLIENTS_PERSON,
                    TemplatePopulateImportConstants.CLIENT_PERSON_SHEET_NAME, ClientPersonConstants.STATUS_COL, 2);

            assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED, statuses.get(0));
            JsonNode entries = datatableHelper.getDatatableEntries(datatable, imported(filledExternalId));
            assertEquals(1, entries.get("data").size());
            assertTrue(entries.toString().contains("Preferred"), entries.toString());
            assertNotEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED, statuses.get(1));
            assertEquals(0, clientHelper.countClientsByExternalId(blankExternalId).intValue());
        } finally {
            cleanUp(datatable, checkId);
        }
    }

    @Test
    void entityClientsAreImportedWithTheirRequiredDatatable() throws IOException, InterruptedException {
        String datatable = createClientDatatable("ENTITY", false,
                List.of(new PostColumnHeaderData().name("registry").type("String").length(50L).mandatory(true)));
        Long checkId = EntityDatatableChecksHelper.createEntityDatatableCheck(CLIENT_APP_TABLE_NAME, datatable, STATUS_CREATE, null)
                .getResourceId();
        try {
            codeHelper.retrieveOrCreateCodeValueId(24L);
            Workbook workbook = downloadTemplate(GlobalEntityType.CLIENTS_ENTITY);
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CLIENT_ENTITY_SHEET_NAME);
            String externalId = Utils.randomStringGenerator("DT_E_", 8);
            Row row = sheet.getRow(1) == null ? sheet.createRow(1) : sheet.getRow(1);
            row.createCell(ClientEntityConstants.NAME_COL).setCellValue(Utils.randomStringGenerator("C_E_", 6));
            row.createCell(ClientEntityConstants.OFFICE_NAME_COL).setCellValue(headOffice(workbook));
            row.createCell(ClientEntityConstants.EXTERNAL_ID_COL).setCellValue(externalId);
            row.createCell(ClientEntityConstants.ACTIVE_COL).setCellValue("False");
            row.createCell(ClientEntityConstants.SUBMITTED_ON_COL).setCellValue(LocalDate.of(2024, 1, 15));
            row.createCell(ClientEntityConstants.ADDRESS_ENABLED).setCellValue("False");
            row.createCell(ClientEntityConstants.CONSTITUTION_COL)
                    .setCellValue(sheet.getRow(1).getCell(ClientEntityConstants.LOOKUP_CONSTITUTION_COL).getStringCellValue());
            row.createCell(column(sheet, datatable + ".registry*")).setCellValue("REG-1");

            List<String> statuses = importAndReadStatuses(workbook, GlobalEntityType.CLIENTS_ENTITY,
                    TemplatePopulateImportConstants.CLIENT_ENTITY_SHEET_NAME, ClientEntityConstants.STATUS_COL, 1);

            assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED, statuses.get(0));
            JsonNode entries = datatableHelper.getDatatableEntries(datatable, imported(externalId));
            assertEquals(1, entries.get("data").size());
            assertTrue(entries.toString().contains("REG-1"), entries.toString());
        } finally {
            cleanUp(datatable, checkId);
        }
    }

    @Test
    void aMultiRowDatatableGetsOneRowPerImportedClient() throws IOException, InterruptedException {
        String datatable = createClientDatatable("PERSON", true,
                List.of(new PostColumnHeaderData().name("child_name").type("String").length(50L).mandatory(true)));
        Long checkId = EntityDatatableChecksHelper.createEntityDatatableCheck(CLIENT_APP_TABLE_NAME, datatable, STATUS_CREATE, null)
                .getResourceId();
        try {
            Workbook workbook = downloadTemplate(GlobalEntityType.CLIENTS_PERSON);
            Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.CLIENT_PERSON_SHEET_NAME);
            String externalId = addPerson(workbook, sheet, 1);
            sheet.getRow(1).createCell(column(sheet, datatable + ".child_name*")).setCellValue("Sam");

            List<String> statuses = importAndReadStatuses(workbook, GlobalEntityType.CLIENTS_PERSON,
                    TemplatePopulateImportConstants.CLIENT_PERSON_SHEET_NAME, ClientPersonConstants.STATUS_COL, 1);

            assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED, statuses.get(0));
            JsonNode entries = datatableHelper.getDatatableEntries(datatable, imported(externalId));
            assertEquals(1, entries.get("data").size());
            assertTrue(entries.toString().contains("Sam"), entries.toString());
        } finally {
            cleanUp(datatable, checkId);
        }
    }

    private Long imported(final String externalId) {
        Long clientId = clientHelper.getClient(externalId).getId();
        importedClients.add(clientId);
        return clientId;
    }

    private void cleanUp(final String datatable, final Long checkId) {
        EntityDatatableChecksHelper.deleteEntityDatatableCheck(checkId);
        importedClients.forEach(clientId -> datatableHelper.deleteDatatableEntries(datatable, clientId));
        importedClients.clear();
        datatableHelper.deleteDatatable(datatable);
    }

    private String createClientDatatable(final String entitySubType, final boolean multiRow, final List<PostColumnHeaderData> columns) {
        PostDataTablesRequest request = new PostDataTablesRequest()
                .datatableName(Utils.uniqueRandomStringGenerator("dt_client_import_", 5).toLowerCase(Locale.ROOT))
                .apptableName(CLIENT_APP_TABLE_NAME).entitySubType(entitySubType).multiRow(multiRow).columns(columns);
        return datatableHelper.createDatatable(request).getResourceIdentifier();
    }

    private Workbook downloadTemplate(final GlobalEntityType legalForm) {
        return bulkImportHelper.downloadTemplate("clients", Map.of("legalFormType", legalForm.toString(), "dateFormat", DATE_FORMAT));
    }

    private List<String> importAndReadStatuses(final Workbook workbook, final GlobalEntityType legalForm, final String sheetName,
            final int statusColumn, final int rows) throws IOException, InterruptedException {
        Long importDocumentId = bulkImportHelper.uploadTemplate("clients", Map.of("legalFormType", legalForm.toString()), workbook,
                "ClientDatatables.xls", "en", DATE_FORMAT);
        try (Workbook output = BulkImportOutputTemplateHelper
                .waitForWorkbook(() -> bulkImportHelper.downloadOutputTemplate(importDocumentId), sheetName, rows, statusColumn)) {
            Sheet sheet = output.getSheet(sheetName);
            return IntStream.rangeClosed(1, rows).mapToObj(i -> sheet.getRow(i).getCell(statusColumn).getStringCellValue()).toList();
        }
    }

    private static String addPerson(final Workbook workbook, final Sheet sheet, final int rowIndex) {
        String externalId = Utils.randomStringGenerator("DT_P_", 8);
        Row row = sheet.getRow(rowIndex) == null ? sheet.createRow(rowIndex) : sheet.getRow(rowIndex);
        row.createCell(ClientPersonConstants.FIRST_NAME_COL).setCellValue(Utils.randomStringGenerator("First", 4));
        row.createCell(ClientPersonConstants.LAST_NAME_COL).setCellValue(Utils.randomStringGenerator("Last", 4));
        row.createCell(ClientPersonConstants.OFFICE_NAME_COL).setCellValue(headOffice(workbook));
        row.createCell(ClientPersonConstants.EXTERNAL_ID_COL).setCellValue(externalId);
        row.createCell(ClientPersonConstants.SUBMITTED_ON_COL).setCellValue(LocalDate.of(2024, 1, 15));
        row.createCell(ClientPersonConstants.ACTIVE_COL).setCellValue("False");
        row.createCell(ClientPersonConstants.ADDRESS_ENABLED_COL).setCellValue("False");
        return externalId;
    }

    private static String headOffice(final Workbook workbook) {
        return workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME).getRow(1).getCell(1).getStringCellValue();
    }

    private static int column(final Sheet sheet, final String header) {
        Row headerRow = sheet.getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        for (int index = 0; index < headerRow.getLastCellNum(); index++) {
            if (headerRow.getCell(index) != null && header.equals(headerRow.getCell(index).getStringCellValue())) {
                return index;
            }
        }
        throw new AssertionError("The template has no column " + header);
    }
}
