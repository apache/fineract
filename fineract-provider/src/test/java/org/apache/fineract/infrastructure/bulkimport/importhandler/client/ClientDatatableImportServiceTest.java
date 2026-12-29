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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.infrastructure.bulkimport.constants.ClientPersonConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.populator.client.ClientDatatableTemplateWriter;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.dataqueries.data.DatatableData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnValueData;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecks;
import org.apache.fineract.infrastructure.dataqueries.domain.EntityDatatableChecksRepository;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableReadService;
import org.apache.fineract.portfolio.client.domain.LegalForm;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClientDatatableImportServiceTest {

    private static final int FIRST = ClientPersonConstants.DATATABLE_START_COL;
    private static final String DATE_FORMAT = "dd MMMM yyyy";

    private final EntityDatatableChecksRepository checks = mock(EntityDatatableChecksRepository.class);
    private final DatatableReadService datatableReadService = mock(DatatableReadService.class);
    private final ClientDatatableImportService service = new ClientDatatableImportService(checks, datatableReadService);

    @BeforeEach
    void setUp() {
        List<EntityDatatableChecks> required = List.of(check("dt_extra"), check("dt_children"));
        when(checks.findByEntityAndStatusAndSubtype("m_client", 100, "Person")).thenReturn(required);
        when(datatableReadService.retrieveDatatable("dt_extra")).thenReturn(DatatableData.create("m_client", "dt_extra", "Person",
                List.of(column("client_id", "int", false, true, null, List.of()), column("note", "varchar", false, false, null, List.of()),
                        column("gender_cd_gender", "int", true, false, "Gender",
                                List.of(new ResultsetColumnValueData(5, "Female"), new ResultsetColumnValueData(6, "Male"))),
                        column("joined_on", "date", true, false, null, List.of()), column("vip", "boolean", true, false, null, List.of()),
                        column("score", "int", true, false, null, List.of()),
                        column("created_at", "timestamp", true, false, null, List.of()))));
        when(datatableReadService.retrieveDatatable("dt_children")).thenReturn(DatatableData.create("m_client", "dt_children", "Person",
                List.of(column("id", "int", false, true, null, List.of()), column("client_id", "int", false, false, null, List.of()),
                        column("child_name", "varchar", false, false, null, List.of()))));
    }

    @Test
    void theTemplateHasOneColumnPerInputColumnOfTheRequiredDatatables() throws IOException {
        try (Workbook workbook = template()) {
            Row header = workbook.getSheetAt(0).getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);

            assertThat(List.of(text(header, FIRST), text(header, FIRST + 1), text(header, FIRST + 2), text(header, FIRST + 3),
                    text(header, FIRST + 4), text(header, FIRST + 5))).containsExactly("dt_extra.note*", "dt_extra.gender_cd_gender",
                            "dt_extra.joined_on", "dt_extra.vip", "dt_extra.score", "dt_children.child_name*");
            assertThat(text(header, FIRST + 6)).isEqualTo("Lookup dt_extra.gender_cd_gender");
            assertThat(text(workbook.getSheetAt(0).getRow(1), FIRST + 6)).isEqualTo("Female-5");
            assertThat(text(workbook.getSheetAt(0).getRow(2), FIRST + 6)).isEqualTo("Male-6");
        }
    }

    @Test
    void mandatoryColumnsAreRecognizedWithOrWithoutTheAsterisk() throws IOException {
        try (Workbook workbook = template()) {
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
            header.getCell(FIRST).setCellValue("dt_extra.note");
            header.getCell(FIRST + 5).setCellValue(" dt_children.child_name * ");

            assertThat(service.readHeader(sheet, FIRST, LegalForm.PERSON)).extracting(ClientDatatableImportService.Column::index)
                    .contains(FIRST, FIRST + 5);
        }
    }

    @Test
    void filledInColumnsAreSentAsTheCreateClientDatatables() throws IOException {
        try (Workbook workbook = template()) {
            Sheet sheet = workbook.getSheetAt(0);
            Row row = sheet.getRow(1);
            row.createCell(FIRST).setCellValue("Preferred");
            row.createCell(FIRST + 1).setCellValue("Male-6");
            row.createCell(FIRST + 2).setCellValue(LocalDate.of(2024, 1, 15));
            row.createCell(FIRST + 3).setCellValue("True");
            row.createCell(FIRST + 4).setCellValue(7);
            row.createCell(FIRST + 5).setCellValue("Sam");

            JsonArray datatables = service.readDatatables(row, service.readHeader(sheet, FIRST, LegalForm.PERSON), DATE_FORMAT, "en");

            assertThat(datatables).hasSize(2);
            JsonObject extra = datatables.get(0).getAsJsonObject();
            assertThat(extra.get("registeredTableName").getAsString()).isEqualTo("dt_extra");
            JsonObject data = extra.getAsJsonObject("data");
            assertThat(data.get("note").getAsString()).isEqualTo("Preferred");
            assertThat(data.get("gender_cd_gender").getAsString()).isEqualTo("6");
            assertThat(data.get("joined_on").getAsString()).isEqualTo("2024-01-15");
            assertThat(data.get("vip").getAsString()).isEqualTo("true");
            assertThat(data.get("score").getAsString()).isEqualTo("7");
            assertThat(data.get("dateFormat").getAsString()).isEqualTo("yyyy-MM-dd");
            assertThat(data.get("locale").getAsString()).isEqualTo("en");
            JsonObject children = datatables.get(1).getAsJsonObject();
            assertThat(children.get("registeredTableName").getAsString()).isEqualTo("dt_children");
            assertThat(children.getAsJsonObject("data").get("child_name").getAsString()).isEqualTo("Sam");
        }
    }

    @Test
    void aDatatableLeftBlankIsNotSent() throws IOException {
        try (Workbook workbook = template()) {
            Sheet sheet = workbook.getSheetAt(0);
            Row row = sheet.getRow(1);
            row.createCell(FIRST).setCellValue("Preferred");

            JsonArray datatables = service.readDatatables(row, service.readHeader(sheet, FIRST, LegalForm.PERSON), DATE_FORMAT, "en");

            assertThat(datatables).hasSize(1);
            assertThat(datatables.get(0).getAsJsonObject().get("registeredTableName").getAsString()).isEqualTo("dt_extra");
        }
    }

    @Test
    void anUnknownLookupValueFailsTheRow() throws IOException {
        try (Workbook workbook = template()) {
            Sheet sheet = workbook.getSheetAt(0);
            Row row = sheet.getRow(1);
            row.createCell(FIRST + 1).setCellValue("Other");
            List<ClientDatatableImportService.Column> columns = service.readHeader(sheet, FIRST, LegalForm.PERSON);

            assertThatThrownBy(() -> service.readDatatables(row, columns, DATE_FORMAT, "en")).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("dt_extra.gender_cd_gender 'Other' not found");
        }
    }

    @Test
    void aBooleanThatIsNotTrueOrFalseFailsTheRow() throws IOException {
        try (Workbook workbook = template()) {
            Sheet sheet = workbook.getSheetAt(0);
            Row row = sheet.getRow(1);
            row.createCell(FIRST + 3).setCellValue("maybe");
            List<ClientDatatableImportService.Column> columns = service.readHeader(sheet, FIRST, LegalForm.PERSON);

            assertThatThrownBy(() -> service.readDatatables(row, columns, DATE_FORMAT, "en")).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("dt_extra.vip must be TRUE or FALSE");
        }
    }

    @Test
    void columnsOfADatatableThatIsNoLongerRequiredAreIgnored() throws IOException {
        try (Workbook workbook = template()) {
            Sheet sheet = workbook.getSheetAt(0);
            List<EntityDatatableChecks> required = List.of(check("dt_children"));
            when(checks.findByEntityAndStatusAndSubtype("m_client", 100, "Person")).thenReturn(required);

            assertThat(service.readHeader(sheet, FIRST, LegalForm.PERSON)).extracting(ClientDatatableImportService.Column::datatable)
                    .containsExactly("dt_children");
        }
    }

    private Workbook template() {
        Workbook workbook = new HSSFWorkbook();
        Sheet sheet = workbook.createSheet(TemplatePopulateImportConstants.CLIENT_PERSON_SHEET_NAME);
        sheet.createRow(TemplatePopulateImportConstants.ROWHEADER_INDEX);
        ClientDatatableTemplateWriter.write(sheet, FIRST, service.requiredDatatables(LegalForm.PERSON), DATE_FORMAT);
        if (sheet.getRow(1) == null) {
            sheet.createRow(1);
        }
        return workbook;
    }

    private static EntityDatatableChecks check(final String datatable) {
        EntityDatatableChecks check = mock(EntityDatatableChecks.class);
        when(check.getDatatableName()).thenReturn(datatable);
        return check;
    }

    private static ResultsetColumnHeaderData column(final String name, final String type, final boolean nullable, final boolean primaryKey,
            final String code, final List<ResultsetColumnValueData> values) {
        final Long length = "varchar".equals(type) ? 50L : null;
        return ResultsetColumnHeaderData.detailed(name, type, length, nullable, primaryKey, values, code, false, false,
                DatabaseType.POSTGRESQL);
    }

    private static String text(final Row row, final int column) {
        return row.getCell(column).getStringCellValue();
    }
}
