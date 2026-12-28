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
package org.apache.fineract.infrastructure.bulkimport.importhandler.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.UserConstants;
import org.apache.fineract.infrastructure.bulkimport.data.Count;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserImportHandlerTest {

    @Mock
    private PortfolioCommandSourceWritePlatformService commandService;

    @Captor
    private ArgumentCaptor<CommandWrapper> command;

    private UserImportHandler handler;
    private Workbook workbook;
    private Sheet sheet;

    @BeforeEach
    void setUp() {
        handler = new UserImportHandler(commandService);
        workbook = new HSSFWorkbook();

        sheet = workbook.createSheet(TemplatePopulateImportConstants.USER_SHEET_NAME);
        sheet.createRow(0).createCell(UserConstants.OFFICE_NAME_COL).setCellValue("Office Name");

        Sheet offices = workbook.createSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);

        Row officeRow = offices.createRow(1);
        officeRow.createCell(0).setCellValue(1);
        officeRow.createCell(1).setCellValue("Head Office");

        Row branchOfficeRow = offices.createRow(2);
        branchOfficeRow.createCell(0).setCellValue(2);
        branchOfficeRow.createCell(1).setCellValue("Branch Office");

        Sheet staff = workbook.createSheet(TemplatePopulateImportConstants.STAFF_SHEET_NAME);

        Row staffRow = staff.createRow(1);
        staffRow.createCell(1).setCellValue("Asha Rao");
        staffRow.createCell(2).setCellValue(5);

        Row secondStaffRow = staff.createRow(2);
        secondStaffRow.createCell(1).setCellValue("Ravi Kumar");
        secondStaffRow.createCell(2).setCellValue(6);

        Sheet roles = workbook.createSheet(TemplatePopulateImportConstants.ROLES_SHEET_NAME);

        Row roleRow = roles.createRow(1);
        roleRow.createCell(0).setCellValue(7);
        roleRow.createCell(1).setCellValue("Teller");

        Row secondRoleRow = roles.createRow(2);
        secondRoleRow.createCell(0).setCellValue(8);
        secondRoleRow.createCell(1).setCellValue("Manager");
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
    void validUserIsImportedSuccessfully() {
        Row row = addUser(1, "asha");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 1).setCellValue("Manager");
        row.getCell(UserConstants.OVERRIDE_PW_EXPIRY_POLICY_COL).setCellValue(false);

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();
        assertThat(status(row)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        verify(commandService).logCommandSource(command.capture());

        CommandWrapper request = command.getValue();
        JsonObject payload = payloadOf(request);

        assertThat(request.actionName()).isEqualTo("CREATE");
        assertThat(request.entityName()).isEqualTo("USER");

        assertThat(payload.get("officeId").getAsLong()).isEqualTo(1L);
        assertThat(payload.get("staffId").getAsLong()).isEqualTo(5L);
        assertThat(payload.get("username").getAsString()).isEqualTo("asha");
        assertThat(payload.get("firstname").getAsString()).isEqualTo("Asha");
        assertThat(payload.get("lastname").getAsString()).isEqualTo("Rao");
        assertThat(payload.get("email").getAsString()).isEqualTo("asha@example.com");
        assertThat(payload.get("sendPasswordToEmail").getAsBoolean()).isTrue();
        assertThat(payload.get("passwordNeverExpires").getAsBoolean()).isFalse();

        assertThat(payload.getAsJsonArray("roles")).hasSize(2);
        assertThat(payload.getAsJsonArray("roles").get(0).getAsLong()).isEqualTo(7L);
        assertThat(payload.getAsJsonArray("roles").get(1).getAsLong()).isEqualTo(8L);
    }

    @Test
    void duplicateRolesAreIncludedOnlyOnce() {
        Row row = addUser(1, "asha");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 1).setCellValue("Manager");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 2).setCellValue("Teller");

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();

        verify(commandService).logCommandSource(command.capture());

        JsonObject payload = payloadOf(command.getValue());

        assertThat(payload.getAsJsonArray("roles")).hasSize(2);
        assertThat(payload.getAsJsonArray("roles").get(0).getAsLong()).isEqualTo(7L);
        assertThat(payload.getAsJsonArray("roles").get(1).getAsLong()).isEqualTo(8L);
    }

    @Test
    void blankRoleBetweenValidRolesStopsFurtherRoleImport() {
        Row row = addUser(1, "asha");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 2).setCellValue("Manager");

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();
        assertThat(status(row)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        verify(commandService).logCommandSource(command.capture());

        JsonObject payload = payloadOf(command.getValue());

        assertThat(payload.getAsJsonArray("roles")).hasSize(1);
        assertThat(payload.getAsJsonArray("roles").get(0).getAsLong()).isEqualTo(7L);
    }

    @Test
    void alreadyImportedUserIsSkipped() {
        Row row = addUser(1, "asha");
        row.createCell(UserConstants.STATUS_COL).setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isZero();
        assertThat(result.getErrorCount()).isZero();

        verifyNoInteractions(commandService);
    }

    @Test
    void continuesImportingUsersWhenOneUserFails() {
        String errorMessage = "Username already exists";

        Row firstUser = addUser(1, "asha");
        Row secondUser = addUser(2, "ravi");

        when(commandService.logCommandSource(any(CommandWrapper.class))).thenThrow(new IllegalStateException(errorMessage))
                .thenReturn(CommandProcessingResult.empty());

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isOne();

        assertThat(status(firstUser)).isEqualTo(errorMessage);
        assertThat(status(secondUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        verify(commandService, times(2)).logCommandSource(command.capture());
    }

    @Test
    void continuesImportingWhenARowCannotBeRead() {
        Sheet roles = workbook.getSheet(TemplatePopulateImportConstants.ROLES_SHEET_NAME);

        // Auditor has a name, but its ID cell is missing.
        Row auditorRow = roles.createRow(3);
        auditorRow.createCell(1).setCellValue("Auditor");

        Row firstUser = addUser(1, "asha");
        firstUser.createCell(UserConstants.ROLE_NAME_START_COL).setCellValue("Auditor");

        Row secondUser = addUser(2, "ravi");

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isOne();

        assertThat(status(firstUser)).isEqualTo("A value in this row is missing or invalid");

        assertThat(status(secondUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        verify(commandService).logCommandSource(command.capture());

        JsonObject payload = payloadOf(command.getValue());
        assertThat(payload.get("username").getAsString()).isEqualTo("ravi");
    }

    @Test
    void retriesFailedUserImportOnSecondAttempt() {
        Row firstUser = addUser(1, "asha");
        Row secondUser = addUser(2, "ravi");

        when(commandService.logCommandSource(any(CommandWrapper.class))).thenThrow(new IllegalStateException("Username already exists"))
                .thenReturn(CommandProcessingResult.empty());

        handler.process(workbook, "en", "dd MMMM yyyy");

        Count retry = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(retry.getSuccessCount()).isOne();
        assertThat(retry.getErrorCount()).isZero();

        assertThat(status(firstUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        assertThat(status(secondUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        verify(commandService, times(3)).logCommandSource(command.capture());

        assertThat(command.getAllValues()).extracting(request -> payloadOf(request).get("username").getAsString()).containsExactly("asha",
                "ravi", "asha");
    }

    @Test
    void optionalColumnsCanBeBlank() {
        Row row = addUser(1, "asha");

        row.getCell(UserConstants.STAFF_NAME_COL).setBlank();
        row.getCell(UserConstants.AUTO_GEN_PW_COL).setBlank();

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();

        verify(commandService).logCommandSource(command.capture());

        JsonObject payload = payloadOf(command.getValue());

        assertThat(payload.has("staffId")).isFalse();
        assertThat(payload.get("sendPasswordToEmail").getAsBoolean()).isFalse();
    }

    @Test
    void importsAllFiveRoles() {
        Sheet roles = workbook.getSheet(TemplatePopulateImportConstants.ROLES_SHEET_NAME);

        Row thirdRoleRow = roles.createRow(3);
        thirdRoleRow.createCell(0).setCellValue(9);
        thirdRoleRow.createCell(1).setCellValue("Auditor");

        Row fourthRoleRow = roles.createRow(4);
        fourthRoleRow.createCell(0).setCellValue(10);
        fourthRoleRow.createCell(1).setCellValue("Supervisor");

        Row fifthRoleRow = roles.createRow(5);
        fifthRoleRow.createCell(0).setCellValue(11);
        fifthRoleRow.createCell(1).setCellValue("Administrator");

        Row row = addUser(1, "asha");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 1).setCellValue("Manager");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 2).setCellValue("Auditor");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 3).setCellValue("Supervisor");
        row.createCell(UserConstants.ROLE_NAME_START_COL + 4).setCellValue("Administrator");

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isOne();
        assertThat(result.getErrorCount()).isZero();

        verify(commandService).logCommandSource(command.capture());

        JsonObject payload = payloadOf(command.getValue());

        assertThat(payload.getAsJsonArray("roles")).hasSize(5);
        assertThat(payload.getAsJsonArray("roles").get(0).getAsLong()).isEqualTo(7L);
        assertThat(payload.getAsJsonArray("roles").get(1).getAsLong()).isEqualTo(8L);
        assertThat(payload.getAsJsonArray("roles").get(2).getAsLong()).isEqualTo(9L);
        assertThat(payload.getAsJsonArray("roles").get(3).getAsLong()).isEqualTo(10L);
        assertThat(payload.getAsJsonArray("roles").get(4).getAsLong()).isEqualTo(11L);
    }

    @Test
    void importsMixedRowsAndContinuesAfterReadAndCommandErrors() {
        String commandError = "Username already exists";

        Row firstUser = addUser(1, "good");

        Row alreadyImportedUser = addUser(2, "already-imported");
        alreadyImportedUser.createCell(UserConstants.STATUS_COL).setCellValue(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        Sheet roles = workbook.getSheet(TemplatePopulateImportConstants.ROLES_SHEET_NAME);

        // Auditor's ID cell is missing, so rows using this role cannot be read.
        Row auditorRow = roles.createRow(3);
        auditorRow.createCell(1).setCellValue("Auditor");

        Row thirdUser = addUser(3, "invalid-one");
        thirdUser.createCell(UserConstants.ROLE_NAME_START_COL).setCellValue("Auditor");

        Row fourthUser = addUser(4, "invalid-two");
        fourthUser.createCell(UserConstants.ROLE_NAME_START_COL).setCellValue("Auditor");

        Row fifthUser = addUser(5, "rejected");
        Row sixthUser = addUser(6, "good-again");

        when(commandService.logCommandSource(any(CommandWrapper.class))).thenReturn(CommandProcessingResult.empty())
                .thenThrow(new IllegalStateException(commandError)).thenReturn(CommandProcessingResult.empty());

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isEqualTo(2);
        assertThat(result.getErrorCount()).isEqualTo(3);

        assertThat(status(sheet.getRow(0))).isEqualTo(TemplatePopulateImportConstants.STATUS_COL_REPORT_HEADER);

        assertThat(status(firstUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        assertThat(status(alreadyImportedUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        assertThat(status(thirdUser)).isEqualTo("A value in this row is missing or invalid");
        assertThat(status(fourthUser)).isEqualTo("A value in this row is missing or invalid");
        assertThat(status(fifthUser)).isEqualTo(commandError);
        assertThat(status(sixthUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        verify(commandService, times(3)).logCommandSource(command.capture());

        assertThat(command.getAllValues()).extracting(request -> payloadOf(request).get("username").getAsString()).containsExactly("good",
                "rejected", "good-again");
    }

    @Test
    void eachRowIsSentWithItsOwnValues() {
        Row firstUser = addUser(1, "asha");

        Row secondUser = addUser(2, "ravi");
        secondUser.getCell(UserConstants.OFFICE_NAME_COL).setCellValue("Branch Office");
        secondUser.getCell(UserConstants.STAFF_NAME_COL).setCellValue("Ravi Kumar");
        secondUser.getCell(UserConstants.FIRST_NAME_COL).setCellValue("Ravi");
        secondUser.getCell(UserConstants.LAST_NAME_COL).setCellValue("Kumar");
        secondUser.getCell(UserConstants.EMAIL_COL).setCellValue("ravi@example.com");
        secondUser.getCell(UserConstants.ROLE_NAME_START_COL).setCellValue("Manager");
        secondUser.getCell(UserConstants.AUTO_GEN_PW_COL).setCellValue(false);
        secondUser.getCell(UserConstants.OVERRIDE_PW_EXPIRY_POLICY_COL).setCellValue(false);

        Count result = handler.process(workbook, "en", "dd MMMM yyyy");

        assertThat(result.getSuccessCount()).isEqualTo(2);
        assertThat(result.getErrorCount()).isZero();

        assertThat(status(firstUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);
        assertThat(status(secondUser)).isEqualTo(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED);

        verify(commandService, times(2)).logCommandSource(command.capture());

        JsonObject firstPayload = payloadOf(command.getAllValues().get(0));
        JsonObject secondPayload = payloadOf(command.getAllValues().get(1));

        assertThat(firstPayload.get("officeId").getAsLong()).isEqualTo(1L);
        assertThat(firstPayload.get("staffId").getAsLong()).isEqualTo(5L);
        assertThat(firstPayload.get("username").getAsString()).isEqualTo("asha");
        assertThat(firstPayload.get("firstname").getAsString()).isEqualTo("Asha");
        assertThat(firstPayload.get("lastname").getAsString()).isEqualTo("Rao");
        assertThat(firstPayload.get("email").getAsString()).isEqualTo("asha@example.com");
        assertThat(firstPayload.get("sendPasswordToEmail").getAsBoolean()).isTrue();
        assertThat(firstPayload.get("passwordNeverExpires").getAsBoolean()).isTrue();

        assertThat(firstPayload.getAsJsonArray("roles")).hasSize(1);
        assertThat(firstPayload.getAsJsonArray("roles").get(0).getAsLong()).isEqualTo(7L);

        assertThat(secondPayload.get("officeId").getAsLong()).isEqualTo(2L);
        assertThat(secondPayload.get("staffId").getAsLong()).isEqualTo(6L);
        assertThat(secondPayload.get("username").getAsString()).isEqualTo("ravi");
        assertThat(secondPayload.get("firstname").getAsString()).isEqualTo("Ravi");
        assertThat(secondPayload.get("lastname").getAsString()).isEqualTo("Kumar");
        assertThat(secondPayload.get("email").getAsString()).isEqualTo("ravi@example.com");
        assertThat(secondPayload.get("sendPasswordToEmail").getAsBoolean()).isFalse();
        assertThat(secondPayload.get("passwordNeverExpires").getAsBoolean()).isFalse();

        assertThat(secondPayload.getAsJsonArray("roles")).hasSize(1);
        assertThat(secondPayload.getAsJsonArray("roles").get(0).getAsLong()).isEqualTo(8L);
    }

    private Row addUser(int rowNumber, String username) {
        Row row = sheet.createRow(rowNumber);

        row.createCell(UserConstants.OFFICE_NAME_COL).setCellValue("Head Office");
        row.createCell(UserConstants.STAFF_NAME_COL).setCellValue("Asha Rao");
        row.createCell(UserConstants.USER_NAME_COL).setCellValue(username);
        row.createCell(UserConstants.FIRST_NAME_COL).setCellValue("Asha");
        row.createCell(UserConstants.LAST_NAME_COL).setCellValue("Rao");
        row.createCell(UserConstants.EMAIL_COL).setCellValue("asha@example.com");
        row.createCell(UserConstants.AUTO_GEN_PW_COL).setCellValue(true);
        row.createCell(UserConstants.OVERRIDE_PW_EXPIRY_POLICY_COL).setCellValue(true);
        row.createCell(UserConstants.ROLE_NAME_START_COL).setCellValue("Teller");

        return row;
    }

    private static String status(Row row) {
        return row.getCell(UserConstants.STATUS_COL).getStringCellValue();
    }

    private static JsonObject payloadOf(CommandWrapper request) {
        return JsonParser.parseString(request.getJson()).getAsJsonObject();
    }
}
