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
package org.apache.fineract.integrationtests.bulkimport.importhandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import feign.FeignException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.GetOfficesResponse;
import org.apache.fineract.client.models.PostRolesRequest;
import org.apache.fineract.client.models.PostUsersRequest;
import org.apache.fineract.client.models.PutRolesRoleIdPermissionsRequest;
import org.apache.fineract.infrastructure.bulkimport.constants.CenterConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.GroupConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.OfficeConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.StaffConstants;
import org.apache.fineract.infrastructure.bulkimport.constants.TemplatePopulateImportConstants;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBulkImportHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCenterHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.OfficeHelper;
import org.apache.fineract.integrationtests.common.Utils;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Verifies that bulk import of offices, staff, groups and centers is only possible for users holding the respective
 * {@code CREATE_OFFICE} / {@code CREATE_STAFF} / {@code CREATE_GROUP} / {@code CREATE_CENTER} permission.
 *
 * <p>
 * Office imports are processed asynchronously row by row, so the no-permission user's upload is accepted but every row
 * is rejected in the output workbook by {@code OfficeImportHandler} and no office is created; granting
 * {@code CREATE_OFFICE} lets the same user import successfully. Staff imports are blocked at the URL level by the
 * {@code CREATE_STAFF} rule on the staff upload endpoint, so the upload itself fails with 403. Group and center
 * uploads, like office uploads, are accepted and authorized per row by their import handlers.
 */
public class BulkImportPermissionTest {

    private static final String TEST_USER_PASSWORD = "AKleRbDhK421$";
    private static final Long HEAD_OFFICE_ID = 1L;
    private static final long IMPORT_WAIT_MILLIS = 60_000L;
    private static final String DATE_FORMAT = "dd MMMM yyyy";

    private FineractFeignClient adminClient;
    private FineractFeignClient limitedClient;
    private Long roleId;

    @BeforeEach
    public void createUserWithoutPermissions() {
        adminClient = FineractFeignClientHelper.getFineractFeignClient();

        final String roleName = Utils.uniqueRandomStringGenerator("TEST_ROLE_", 10);
        roleId = adminClient.roles().createRole(new PostRolesRequest().name(roleName).description("Role without permissions"))
                .getResourceId();

        final String firstname = Utils.randomFirstNameGenerator();
        final String lastname = Utils.randomLastNameGenerator();
        final String userName = Utils.uniqueRandomStringGenerator("testUserName", 4);
        adminClient.users()
                .createUser(new PostUsersRequest().addRolesItem(roleId).email(firstname + "." + lastname + "@whatever.mifos.org")
                        .firstname(firstname).lastname(lastname).repeatPassword(TEST_USER_PASSWORD).sendPasswordToEmail(false)
                        .officeId(HEAD_OFFICE_ID).username(userName).password(TEST_USER_PASSWORD));

        limitedClient = FineractFeignClientHelper.createNewFineractFeignClient(userName, TEST_USER_PASSWORD);
    }

    @Test
    public void testOfficeImportRequiresCreateOfficePermission() throws Exception {
        FeignBulkImportHelper adminBulkImportHelper = new FeignBulkImportHelper(adminClient);
        FeignBulkImportHelper limitedBulkImportHelper = new FeignBulkImportHelper(limitedClient);

        String officeName = Utils.uniqueRandomStringGenerator("Test_Off_", 6);
        try (Workbook workbook = adminBulkImportHelper.downloadTemplate("offices", Map.of("dateFormat", "dd MMMM yyyy"))) {
            fillOfficeRow(workbook, officeName);

            // the no-permission user can upload, but the per-row check rejects every row;
            // the output workbook is fetched as admin because the limited user lacks READ_IMPORT
            Long deniedImportId = limitedBulkImportHelper.uploadTemplate("offices", Map.of(), workbook, "Office.xls", "en", "dd MMMM yyyy");
            assertNotNull(deniedImportId);

            try (Workbook outputWorkbook = BulkImportOutputTemplateHelper.waitForWorkbook(
                    () -> adminBulkImportHelper.downloadOutputTemplate(deniedImportId), TemplatePopulateImportConstants.OFFICE_SHEET_NAME,
                    1, OfficeConstants.STATUS_COL, IMPORT_WAIT_MILLIS)) {
                Sheet officeSheet = outputWorkbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);
                String status = officeSheet.getRow(1).getCell(OfficeConstants.STATUS_COL).getStringCellValue();
                assertTrue(status.contains("no authority"), "expected permission error in status column but was: " + status);
            }

            List<GetOfficesResponse> offices = new FeignOfficeHelper(adminClient).retrieveAllOffices();
            assertFalse(offices.stream().anyMatch(office -> officeName.equals(office.getName())),
                    "office was created although the user lacks CREATE_OFFICE");

            // granting CREATE_OFFICE lets the same limited user (without ALL_FUNCTIONS) import the workbook
            adminClient.roles().updateRolePermissions(roleId,
                    new PutRolesRoleIdPermissionsRequest().putPermissionsItem("CREATE_OFFICE", true));

            Long allowedImportId = limitedBulkImportHelper.uploadTemplate("offices", Map.of(), workbook, "Office.xls", "en",
                    "dd MMMM yyyy");
            assertNotNull(allowedImportId);

            try (Workbook outputWorkbook = BulkImportOutputTemplateHelper.waitForWorkbook(
                    () -> adminBulkImportHelper.downloadOutputTemplate(allowedImportId), TemplatePopulateImportConstants.OFFICE_SHEET_NAME,
                    1, OfficeConstants.STATUS_COL, IMPORT_WAIT_MILLIS)) {
                Sheet officeSheet = outputWorkbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);
                assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED,
                        officeSheet.getRow(1).getCell(OfficeConstants.STATUS_COL).getStringCellValue());
            }
            assertTrue(new FeignOfficeHelper(adminClient).retrieveAllOffices().stream()
                    .anyMatch(office -> officeName.equals(office.getName())), "user with CREATE_OFFICE permission failed to import office");
        }
    }

    @Test
    public void testStaffImportIsRejectedForUserWithoutCreateStaffPermission() throws Exception {
        FeignBulkImportHelper adminBulkImportHelper = new FeignBulkImportHelper(adminClient);
        FeignBulkImportHelper limitedBulkImportHelper = new FeignBulkImportHelper(limitedClient);

        try (Workbook workbook = adminBulkImportHelper.downloadTemplate("staff", Map.of("dateFormat", "dd MMMM yyyy"))) {
            String officeName = workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME).getRow(1).getCell(1)
                    .getStringCellValue();
            fillStaffRow(workbook, officeName);

            // staff upload is protected at the URL level by the CREATE_STAFF rule on the staff upload endpoint
            FeignException.Forbidden exception = assertThrows(FeignException.Forbidden.class,
                    () -> limitedBulkImportHelper.uploadTemplate("staff", Map.of(), workbook, "Staff.xls", "en", "dd MMMM yyyy"));
            assertEquals(403, exception.status());
        }
    }

    @Test
    public void testGroupImportRequiresCreateGroupPermission() throws Exception {
        FeignBulkImportHelper adminBulkImportHelper = new FeignBulkImportHelper(adminClient);
        FeignBulkImportHelper limitedBulkImportHelper = new FeignBulkImportHelper(limitedClient);
        FeignGroupHelper groupHelper = new FeignGroupHelper(adminClient);

        // a new office, so its name occurs once in the template's office sheet and it has no groups yet
        OfficeHelper officeHelper = new OfficeHelper();
        Long officeId = officeHelper.createOffice(LocalDate.of(2000, 5, 2)).getResourceId();
        String officeName = officeHelper.retrieveOffice(officeId).getName();
        String groupName = Utils.uniqueRandomStringGenerator("Imported_Group_", 6);

        try (Workbook workbook = adminBulkImportHelper.downloadTemplate("groups", Map.of("dateFormat", DATE_FORMAT))) {
            Row row = firstDataRow(workbook.getSheet(TemplatePopulateImportConstants.GROUP_SHEET_NAME));
            row.createCell(GroupConstants.NAME_COL).setCellValue(groupName);
            row.createCell(GroupConstants.OFFICE_NAME_COL).setCellValue(officeName);
            row.createCell(GroupConstants.ACTIVE_COL).setCellValue(false);
            row.createCell(GroupConstants.SUBMITTED_ON_DATE_COL)
                    .setCellValue(new SimpleDateFormat(DATE_FORMAT, Locale.US).parse("04 March 2011"));

            Long deniedImportId = limitedBulkImportHelper.uploadTemplate("groups", Map.of(), workbook, "Group.xls", "en", DATE_FORMAT);
            try (Workbook outputWorkbook = BulkImportOutputTemplateHelper.waitForWorkbook(
                    () -> adminBulkImportHelper.downloadOutputTemplate(deniedImportId), TemplatePopulateImportConstants.GROUP_SHEET_NAME, 1,
                    GroupConstants.STATUS_COL, IMPORT_WAIT_MILLIS)) {
                Row outputRow = outputWorkbook.getSheet(TemplatePopulateImportConstants.GROUP_SHEET_NAME).getRow(1);
                assertEquals(TemplatePopulateImportConstants.STATUS_CREATION_FAILED,
                        outputRow.getCell(GroupConstants.STATUS_COL).getStringCellValue());
                assertEquals("User has no authority to create groups", outputRow.getCell(GroupConstants.FAILURE_COL).getStringCellValue());
            }
            assertTrue(groupHelper.retrieveOrphanGroups(officeId).stream().noneMatch(group -> groupName.equals(group.getName())),
                    "group was created although the user lacks CREATE_GROUP");

            adminClient.roles().updateRolePermissions(roleId,
                    new PutRolesRoleIdPermissionsRequest().putPermissionsItem("CREATE_GROUP", true));

            Long allowedImportId = limitedBulkImportHelper.uploadTemplate("groups", Map.of(), workbook, "Group.xls", "en", DATE_FORMAT);
            try (Workbook outputWorkbook = BulkImportOutputTemplateHelper.waitForWorkbook(
                    () -> adminBulkImportHelper.downloadOutputTemplate(allowedImportId), TemplatePopulateImportConstants.GROUP_SHEET_NAME,
                    1, GroupConstants.STATUS_COL, IMPORT_WAIT_MILLIS)) {
                Row outputRow = outputWorkbook.getSheet(TemplatePopulateImportConstants.GROUP_SHEET_NAME).getRow(1);
                assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED,
                        outputRow.getCell(GroupConstants.STATUS_COL).getStringCellValue(), failure(outputRow, GroupConstants.FAILURE_COL));
            }
            assertEquals(1, groupHelper.retrieveOrphanGroups(officeId).stream().filter(group -> groupName.equals(group.getName())).count());
        }
    }

    @Test
    public void testCenterImportRequiresCreateCenterPermission() throws Exception {
        FeignBulkImportHelper adminBulkImportHelper = new FeignBulkImportHelper(adminClient);
        FeignBulkImportHelper limitedBulkImportHelper = new FeignBulkImportHelper(limitedClient);
        FeignCenterHelper centerHelper = new FeignCenterHelper(adminClient);

        // a new office, so its name occurs once in the template's office sheet
        OfficeHelper officeHelper = new OfficeHelper();
        Long officeId = officeHelper.createOffice(LocalDate.of(2000, 5, 2)).getResourceId();
        String officeName = officeHelper.retrieveOffice(officeId).getName();
        String centerName = Utils.uniqueRandomStringGenerator("Imported_Center_", 6);

        try (Workbook workbook = adminBulkImportHelper.downloadTemplate("centers", Map.of("dateFormat", DATE_FORMAT))) {
            Row row = firstDataRow(workbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME));
            row.createCell(CenterConstants.CENTER_NAME_COL).setCellValue(centerName);
            row.createCell(CenterConstants.OFFICE_NAME_COL).setCellValue(officeName);
            row.createCell(CenterConstants.ACTIVE_COL).setCellValue(false);
            row.createCell(CenterConstants.SUBMITTED_ON_DATE_COL)
                    .setCellValue(new SimpleDateFormat(DATE_FORMAT, Locale.US).parse("04 March 2011"));

            Long deniedImportId = limitedBulkImportHelper.uploadTemplate("centers", Map.of(), workbook, "Center.xls", "en", DATE_FORMAT);
            try (Workbook outputWorkbook = BulkImportOutputTemplateHelper.waitForWorkbook(
                    () -> adminBulkImportHelper.downloadOutputTemplate(deniedImportId), TemplatePopulateImportConstants.CENTER_SHEET_NAME,
                    1, CenterConstants.STATUS_COL, IMPORT_WAIT_MILLIS)) {
                Row outputRow = outputWorkbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME).getRow(1);
                assertEquals(TemplatePopulateImportConstants.STATUS_CREATION_FAILED,
                        outputRow.getCell(CenterConstants.STATUS_COL).getStringCellValue());
                assertEquals("User has no authority to create centers",
                        outputRow.getCell(CenterConstants.FAILURE_COL).getStringCellValue());
            }
            assertTrue(centerHelper.listCenters().stream().noneMatch(center -> centerName.equals(center.getName())),
                    "center was created although the user lacks CREATE_CENTER");

            adminClient.roles().updateRolePermissions(roleId,
                    new PutRolesRoleIdPermissionsRequest().putPermissionsItem("CREATE_CENTER", true));

            Long allowedImportId = limitedBulkImportHelper.uploadTemplate("centers", Map.of(), workbook, "Center.xls", "en", DATE_FORMAT);
            try (Workbook outputWorkbook = BulkImportOutputTemplateHelper.waitForWorkbook(
                    () -> adminBulkImportHelper.downloadOutputTemplate(allowedImportId), TemplatePopulateImportConstants.CENTER_SHEET_NAME,
                    1, CenterConstants.STATUS_COL, IMPORT_WAIT_MILLIS)) {
                Row outputRow = outputWorkbook.getSheet(TemplatePopulateImportConstants.CENTER_SHEET_NAME).getRow(1);
                assertEquals(TemplatePopulateImportConstants.STATUS_CELL_IMPORTED,
                        outputRow.getCell(CenterConstants.STATUS_COL).getStringCellValue(),
                        failure(outputRow, CenterConstants.FAILURE_COL));
            }
            assertEquals(1, centerHelper.listCenters().stream().filter(center -> centerName.equals(center.getName())).count());
        }
    }

    private static Row firstDataRow(Sheet sheet) {
        return sheet.getRow(1) == null ? sheet.createRow(1) : sheet.getRow(1);
    }

    private static String failure(Row row, int failureColumn) {
        return row.getCell(failureColumn) == null ? "" : row.getCell(failureColumn).getStringCellValue();
    }

    private static void fillOfficeRow(Workbook workbook, String officeName) throws ParseException {
        Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.OFFICE_SHEET_NAME);
        Row firstOfficeRow = sheet.getRow(1);
        firstOfficeRow.createCell(OfficeConstants.OFFICE_NAME_COL).setCellValue(officeName);
        firstOfficeRow.createCell(OfficeConstants.PARENT_OFFICE_NAME_COL)
                .setCellValue(firstOfficeRow.getCell(OfficeConstants.LOOKUP_OFFICE_COL).getStringCellValue());
        firstOfficeRow.createCell(OfficeConstants.PARENT_OFFICE_ID_COL)
                .setCellValue(firstOfficeRow.getCell(OfficeConstants.LOOKUP_OFFICE_ID_COL).getNumericCellValue());
        Date date = new SimpleDateFormat("dd MMMM yyyy", Locale.US).parse("14 May 2001");
        firstOfficeRow.createCell(OfficeConstants.OPENED_ON_COL).setCellValue(date);
    }

    private static void fillStaffRow(Workbook workbook, String officeName) {
        Sheet sheet = workbook.getSheet(TemplatePopulateImportConstants.EMPLOYEE_SHEET_NAME);
        Row firstStaffRow = sheet.getRow(1);
        if (firstStaffRow == null) {
            firstStaffRow = sheet.createRow(1);
        }
        firstStaffRow.createCell(StaffConstants.OFFICE_NAME_COL).setCellValue(officeName);
        firstStaffRow.createCell(StaffConstants.FIRST_NAME_COL).setCellValue(Utils.randomFirstNameGenerator());
        firstStaffRow.createCell(StaffConstants.LAST_NAME_COL).setCellValue(Utils.randomLastNameGenerator());
        firstStaffRow.createCell(StaffConstants.IS_LOAN_OFFICER).setCellValue(false);
        firstStaffRow.createCell(StaffConstants.JOINED_ON_COL).setCellValue(new Date());
        firstStaffRow.createCell(StaffConstants.EXTERNAL_ID_COL).setCellValue(Utils.uniqueRandomStringGenerator("STF_", 6));
        firstStaffRow.createCell(StaffConstants.IS_ACTIVE_COL).setCellValue(true);
    }
}
