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
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GroupActivationTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 1, 1);

    @Mock
    private AppUser user;

    private Group group;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE)));
        Office office = Office.headOffice("Head Office", BUSINESS_DATE.minusDays(2), ExternalId.empty());
        GroupLevel groupLevel = new GroupLevel(null, false, "Group", false, true);
        group = Group.newGroup(office, null, null, groupLevel, "Pending Group", null, false, null, Set.of(), Set.of(),
                BUSINESS_DATE.minusDays(1), user, "GRP001");
    }

    @AfterEach
    void resetContext() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void activateRejectsFutureActivationDate() {
        LocalDate activationDate = BUSINESS_DATE.plusDays(1);

        PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class,
                () -> group.activate(user, activationDate));

        assertEquals(1, exception.getErrors().size());
        ApiParameterError error = exception.getErrors().getFirst();
        assertEquals("activationDate", error.getParameterName());
        assertEquals("error.msg.group.activationDate.in.the.future", error.getUserMessageGlobalisationCode());
    }

    @Test
    void activateSetsStatusDateAndUser() {
        group.activate(user, BUSINESS_DATE);

        assertTrue(group.isActive());
        assertEquals(BUSINESS_DATE, group.getActivationDate());
        assertSame(user, group.getActivatedBy());
    }
}
