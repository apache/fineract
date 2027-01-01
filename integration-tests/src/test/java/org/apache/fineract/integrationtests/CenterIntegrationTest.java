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
package org.apache.fineract.integrationtests;

import static org.apache.fineract.client.feign.util.FeignCalls.ok;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.models.ClientData;
import org.apache.fineract.client.models.GetCentersCenterIdResponse;
import org.apache.fineract.client.models.GetCentersGroupMembers;
import org.apache.fineract.client.models.GetCentersPageItems;
import org.apache.fineract.client.models.PutCentersCenterIdRequest;
import org.apache.fineract.client.models.PutCentersChanges;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCenterHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignClientHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGlobalConfigurationHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignStaffHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Center integration tests. */
public class CenterIntegrationTest {

    private static final LocalDate OFFICE_OPENING_DATE = LocalDate.of(2007, 7, 1);
    private static final String GROUP_ACTIVATION_DATE = "04 March 2011";
    private static final int BAD_REQUEST = 400;
    private static final int NOT_FOUND = 404;
    private FeignCenterHelper centerHelper;
    private FeignStaffHelper staffHelper;
    private FeignGroupHelper groupHelper;
    private FeignOfficeHelper officeHelper;

    @BeforeEach
    public void setup() {
        FineractFeignClient fineractClient = FineractFeignClientHelper.getFineractFeignClient();
        this.centerHelper = new FeignCenterHelper(fineractClient);
        this.staffHelper = new FeignStaffHelper(fineractClient);
        this.groupHelper = new FeignGroupHelper(fineractClient);
        this.officeHelper = new FeignOfficeHelper(fineractClient);
    }

    /**
     * Regression tests for the SQL injection fix in CenterReadPlatformServiceImpl, for the plain and the paginated
     * listing. A malicious {@code orderBy} that tries to read data from another table must be rejected with a
     * validation error. A {@code sortOrder} other than exactly ASC or DESC must also be rejected: the SQL validator
     * does not catch that payload, so only the allow-list stops it.
     */
    @ParameterizedTest(name = "orderBy={0}, sortOrder={1}, paged={2}")
    @CsvSource(delimiter = '|', value = { "id, (select password from m_appuser limit 1)-- -|ASC|false",
            "id, (select password from m_appuser limit 1)-- -|ASC|true", "id|ASC, (select password from m_appuser limit 1)|false",
            "id|ASC, (select password from m_appuser limit 1)|true" })
    public void testListCentersRejectsSqlInjectionInOrdering(String orderBy, String sortOrder, boolean paged) {
        assertEquals(BAD_REQUEST, centerHelper.listCentersExpectingError(orderBy, sortOrder, paged).getStatus(),
                "Expected a validation error, not a silent 200");
    }

    @Test
    public void testCenterCreationWithoutExternalIdGeneratesOne() {
        final FeignGlobalConfigurationHelper globalConfigurationHelper = new FeignGlobalConfigurationHelper(
                FineractFeignClientHelper.getFineractFeignClient());
        globalConfigurationHelper.manageConfigurations(GlobalConfigurationConstants.ENABLE_AUTO_GENERATED_EXTERNAL_ID, true);
        try {
            Long officeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getResourceId();
            String name = "TestNoExternalId" + new Timestamp(new Date().getTime());
            Long resourceId = centerHelper.createCenter(name, officeId).getResourceId();
            GetCentersCenterIdResponse center = centerHelper.retrieveCenter(resourceId);

            assertNotNull(center);
            assertNotNull(center.getExternalId());
            assertFalse(center.getExternalId().isBlank());
            assertNotEquals("null", center.getExternalId());
        } finally {
            globalConfigurationHelper.manageConfigurations(GlobalConfigurationConstants.ENABLE_AUTO_GENERATED_EXTERNAL_ID, false);
        }
    }

    @Test
    public void testListCenters() {
        List<GetCentersPageItems> paginatedList = centerHelper.paginatedListCenters();
        List<GetCentersPageItems> list = centerHelper.listCenters();

        assertNotNull(paginatedList);
        assertNotNull(list);
        // Neither listing declares an order, so compare them by id.
        assertEquals(byId(paginatedList), byId(list));
    }

    @Test
    public void testVoidCenterRetrieval() {
        // Centers and groups use the same ID sequence, so "last center ID + 1" can be a group.
        long nonExistentId = Integer.MAX_VALUE;

        assertEquals(NOT_FOUND, centerHelper.retrieveCenterExpectingError(nonExistentId).getStatus(),
                "Expected 404 for non-existent center");
    }

    @Test
    public void testCenterUpdate() {
        Long officeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getResourceId();
        String name = "TestFullCreation" + new Timestamp(new Date().getTime());
        String externalId = UUID.randomUUID().toString();
        Long staffId = staffHelper.createStaff().getResourceId();
        List<Long> groupMembers = generateGroupMembers(3, officeId);
        Long resourceId = centerHelper.createCenter(name, officeId, externalId, staffId, groupMembers, null).getResourceId();
        GetCentersCenterIdResponse createdCenter = centerHelper.retrieveCenter(resourceId);

        assertNotNull(createdCenter);
        assertEquals(name, createdCenter.getName());
        assertEquals(officeId, createdCenter.getOfficeId());
        assertEquals(externalId, createdCenter.getExternalId());
        assertEquals(staffId, createdCenter.getStaffId());
        assertFalse(createdCenter.getActive());
        assertEquals(groupMembers, groupMemberIds(createdCenter));

        String newName = "TestCenterUpdateNew" + new Timestamp(new Date().getTime());
        String newExternalId = UUID.randomUUID().toString();
        Long newStaffId = staffHelper.createStaff().getResourceId();
        List<Long> associateGroupMembers = generateGroupMembers(2, officeId);

        List<Long> associateResponse = centerHelper.associateGroups(resourceId, associateGroupMembers);
        assertEquals(associateGroupMembers.stream().sorted().toList(), associateResponse.stream().sorted().toList());

        List<Long> newGroupMembers = new ArrayList<>(groupMembers);
        newGroupMembers.addAll(associateGroupMembers);

        PutCentersCenterIdRequest request = new PutCentersCenterIdRequest().name(newName).externalId(newExternalId).staffId(newStaffId);
        PutCentersChanges changes = centerHelper.updateCenter(resourceId, request);
        assertNotNull(changes);
        assertEquals(newName, changes.getName());
        assertEquals(newExternalId, changes.getExternalId());
        assertEquals(newStaffId, changes.getStaffId());

        GetCentersCenterIdResponse center = centerHelper.retrieveCenter(resourceId);
        assertNotNull(center);
        assertEquals(newName, center.getName());
        assertEquals(newExternalId, center.getExternalId());
        assertEquals(newStaffId, center.getStaffId());
        assertEquals(newGroupMembers, groupMemberIds(center));
    }

    @Test
    public void testCenterDeletion() {
        Long officeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getResourceId();
        String name = "TestBasicCreation" + new Timestamp(new Date().getTime());
        Long resourceId = centerHelper.createCenter(name, officeId).getResourceId();

        centerHelper.deleteCenter(resourceId);

        // Verify the delete took effect: a subsequent retrieval must 404.
        assertEquals(NOT_FOUND, centerHelper.retrieveCenterExpectingError(resourceId).getStatus(), "Expected 404 after deletion");
    }

    @Test
    public void testStaffAssignmentDuringCenterCreation() {
        Long staffId = staffHelper.createStaff().getResourceId();
        assertNotNull(staffId);

        Long centerId = centerHelper.createActiveCenterWithStaff(staffId).getResourceId();
        GetCentersCenterIdResponse center = centerHelper.retrieveCenter(centerId);
        assertNotNull(center);
        assertEquals(centerId, center.getId());
        assertEquals(staffId, center.getStaffId());
        assertTrue(center.getActive());
    }

    @Test
    public void testUnassignStaffToCenter() {
        Long staffId = staffHelper.createStaff().getResourceId();
        assertNotNull(staffId);

        Long centerId = centerHelper.createActiveCenter().getResourceId();
        assertEquals(centerId, centerHelper.retrieveCenter(centerId).getId());

        assertEquals(staffId, centerHelper.assignStaff(centerId, staffId).getStaffId(), "Verify assigned staff id is the same as id sent");
        GetCentersCenterIdResponse centerWithStaffAssigned = centerHelper.retrieveCenter(centerId);
        assertNotNull(centerWithStaffAssigned);
        assertEquals(centerId, centerWithStaffAssigned.getId());
        assertEquals(staffId, centerWithStaffAssigned.getStaffId());

        assertNull(centerHelper.unassignStaff(centerId, staffId).getStaffId(), "Verify staffId is null after unassigning");
        GetCentersCenterIdResponse centerWithStaffUnassigned = centerHelper.retrieveCenter(centerId);
        assertNotNull(centerWithStaffUnassigned);
        assertEquals(centerId, centerWithStaffUnassigned.getId());
        assertNull(centerWithStaffUnassigned.getStaffId());
    }

    @Test
    public void testCentersOrphanGroups() {
        Long officeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getResourceId();

        String name = "TestBasicCreation" + new Timestamp(new Date().getTime());
        Long resourceId = centerHelper.createCenter(name, officeId).getResourceId();
        GetCentersCenterIdResponse center = centerHelper.retrieveCenter(resourceId);
        assertNotNull(center);
        assertEquals(name, center.getName());
        assertEquals(officeId, center.getOfficeId());
        assertFalse(center.getActive());

        // Test retrieval by listing all centers
        Long id = centerHelper.listCenters().get(0).getId();
        assertTrue(id > 0);

        GetCentersCenterIdResponse retrievedCenter = centerHelper.retrieveCenter(id);
        assertNotNull(retrievedCenter);
        assertNotNull(retrievedCenter.getName());
        assertNotNull(retrievedCenter.getHierarchy());
        assertNotNull(retrievedCenter.getOfficeName());

        centerHelper.associateGroups(resourceId, generateGroupMembers(2, officeId));
        // All groups now have a center as parent, so there are no orphan groups for the office.
        assertTrue(groupHelper.retrieveOrphanGroups(officeId).isEmpty());
    }

    private List<Long> generateGroupMembers(int size, Long officeId) {
        List<Long> groupMembers = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            groupMembers.add(groupHelper.createActiveGroup(officeId, GROUP_ACTIVATION_DATE).getGroupId());
        }
        return groupMembers;
    }

    private static List<Long> groupMemberIds(GetCentersCenterIdResponse center) {
        return center.getGroupMembers().stream().map(GetCentersGroupMembers::getId).toList();
    }

    @Test
    public void testListCentersByMeetingDate() {
        Long officeId = officeHelper.createOffice(OFFICE_OPENING_DATE).getResourceId();
        Long staffId = staffHelper.createStaff(officeId, "01 January 2011").getResourceId();

        assertTrue(centerHelper.listCentersByMeetingDate(officeId, staffId, LocalDate.of(2026, 9, 22)).isEmpty());
    }

    @Test
    public void testMeetingTemplateListsEachActiveClientOfTheCenterOnce() {
        FineractFeignClient fineractClient = FineractFeignClientHelper.getFineractFeignClient();
        FeignClientHelper clientHelper = new FeignClientHelper(fineractClient);
        Long clientInBothGroups = clientHelper.createClient();
        Long clientInOneGroup = clientHelper.createClient();

        Long centerId = centerHelper.createActiveCenter().getResourceId();
        List<Long> groupIds = generateGroupMembers(2, FeignGroupHelper.DEFAULT_OFFICE_ID);
        groupHelper.associateClient(groupIds.get(0), clientInBothGroups);
        groupHelper.associateClient(groupIds.get(1), clientInBothGroups);
        groupHelper.associateClient(groupIds.get(1), clientInOneGroup);
        centerHelper.associateGroups(centerId, groupIds);

        List<Long> clientIds = ok(() -> fineractClient.meetings().retrieveTemplateMeeting("centers", centerId, (Long) null)).getClients()
                .stream().map(ClientData::getId).sorted().toList();

        assertEquals(List.of(clientInBothGroups, clientInOneGroup), clientIds);
    }

    private static List<GetCentersPageItems> byId(List<GetCentersPageItems> centers) {
        return centers.stream().sorted(Comparator.comparing(GetCentersPageItems::getId)).toList();
    }
}
