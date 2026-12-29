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
package org.apache.fineract.portfolio.group.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.staff.domain.Staff;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GroupActivationTest {

    private static final LocalDate ACTIVATION_DATE = LocalDate.of(2026, 1, 1);

    @Mock
    private AppUser user;
    @Mock
    private Staff staff;

    private Group center;

    @BeforeEach
    void setUp() {
        Office office = Office.headOffice("Head Office", ACTIVATION_DATE.minusDays(2), ExternalId.empty());
        GroupLevel centerLevel = new GroupLevel(null, true, "Center", true, false);
        center = Group.newGroup(office, staff, null, centerLevel, "Pending Center", null, false, null, Set.of(), Set.of(),
                ACTIVATION_DATE.minusDays(1), user, "CTR001");
        center.setStaffHistory(new HashSet<>());
    }

    @Test
    void activateRejectsAlreadyActiveCenterWithoutAddingStaffHistory() {
        center.activate(user, ACTIVATION_DATE);
        Set<StaffAssignmentHistory> originalHistory = Set.copyOf(center.getStaffHistory());

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> center.activate(user, ACTIVATION_DATE.plusDays(1)));

        assertEquals(1, exception.getErrors().size());
        ApiParameterError error = exception.getErrors().getFirst();
        assertEquals("active", error.getParameterName());
        assertEquals("error.msg.group.already.active", error.getUserMessageGlobalisationCode());
        assertEquals(ACTIVATION_DATE, center.getActivationDate());
        assertSame(user, center.getActivatedBy());
        assertEquals(originalHistory, center.getStaffHistory());
    }

    @Test
    void activateSetsStatusDateAndUserAndRecordsStaffAssignment() {
        center.activate(user, ACTIVATION_DATE);

        assertTrue(center.isActive());
        assertEquals(ACTIVATION_DATE, center.getActivationDate());
        assertSame(user, center.getActivatedBy());
        assertEquals(1, center.getStaffHistory().size());
        assertEquals(ACTIVATION_DATE, center.getStaffHistory().iterator().next().getStartDate());
    }
}
