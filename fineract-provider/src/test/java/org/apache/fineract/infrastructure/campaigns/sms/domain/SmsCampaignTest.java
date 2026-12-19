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
package org.apache.fineract.infrastructure.campaigns.sms.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.apache.fineract.infrastructure.campaigns.constants.CampaignType;
import org.apache.fineract.infrastructure.campaigns.sms.constants.SmsCampaignTriggerType;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.test.util.ReflectionTestUtils;

class SmsCampaignTest {

    private static final LocalDate ORIGINAL_DATE = LocalDate.of(2026, 1, 15);
    private static final LocalDate TRANSITION_DATE = ORIGINAL_DATE.plusDays(1);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final AppUser originalUser = mock(AppUser.class);
    private final AppUser currentUser = mock(AppUser.class);

    @Test
    void activationRejectsActiveCampaignWithoutReplacingOriginalApproval() {
        final SmsCampaign campaign = activeCampaign(SmsCampaignTriggerType.DIRECT);

        assertErrorCode("error.msg.campaign.already.active", () -> campaign.activate(currentUser, DATE_FORMATTER, TRANSITION_DATE));

        assertTrue(campaign.isActive());
        assertEquals(ORIGINAL_DATE, campaign.getActivationDate());
        assertSame(originalUser, ReflectionTestUtils.getField(campaign, "approvedBy"));
    }

    @Test
    void activationRecordsApprovalAndMovesPendingCampaignToActive() {
        final SmsCampaign campaign = pendingCampaign(SmsCampaignTriggerType.DIRECT);

        campaign.activate(currentUser, DATE_FORMATTER, TRANSITION_DATE);

        assertTrue(campaign.isActive());
        assertEquals(TRANSITION_DATE, campaign.getActivationDate());
        assertSame(currentUser, ReflectionTestUtils.getField(campaign, "approvedBy"));
    }

    @Test
    void closureRejectsClosedCampaignWithoutReplacingOriginalClosure() {
        final SmsCampaign campaign = closedCampaign();

        assertErrorCode("error.msg.campaign.already.closed", () -> campaign.close(currentUser, DATE_FORMATTER, TRANSITION_DATE));

        assertTrue(campaign.isClosed());
        assertEquals(ORIGINAL_DATE, campaign.getClosureDate());
        assertSame(originalUser, ReflectionTestUtils.getField(campaign, "closedBy"));
    }

    @Test
    void closureRecordsClosureAndClearsScheduledTriggers() {
        final SmsCampaign campaign = activeCampaign(SmsCampaignTriggerType.SCHEDULE);
        final LocalDateTime lastTrigger = ORIGINAL_DATE.atStartOfDay();
        final LocalDateTime nextTrigger = TRANSITION_DATE.plusDays(1).atStartOfDay();
        campaign.setLastTriggerDate(lastTrigger);
        campaign.setNextTriggerDate(nextTrigger);

        campaign.close(currentUser, DATE_FORMATTER, TRANSITION_DATE);

        assertTrue(campaign.isClosed());
        assertEquals(TRANSITION_DATE, campaign.getClosureDate());
        assertSame(currentUser, ReflectionTestUtils.getField(campaign, "closedBy"));
        assertNull(campaign.getLastTriggerDate());
        assertNull(campaign.getNextTriggerDate());
    }

    @Test
    void reactivationRejectsActiveCampaignWithoutChangingIt() {
        final SmsCampaign campaign = activeCampaign(SmsCampaignTriggerType.DIRECT);
        campaign.updateIsVisible(false);

        assertErrorCode("error.msg.campaign.must.be.closed", () -> campaign.reactivate(currentUser, DATE_FORMATTER, TRANSITION_DATE));

        assertTrue(campaign.isActive());
        assertEquals(ORIGINAL_DATE, campaign.getActivationDate());
        assertSame(originalUser, ReflectionTestUtils.getField(campaign, "approvedBy"));
        assertEquals(Boolean.FALSE, ReflectionTestUtils.getField(campaign, "isVisible"));
    }

    @Test
    void reactivationRecordsApprovalRestoresVisibilityAndClearsClosure() {
        final SmsCampaign campaign = closedCampaign();
        campaign.updateIsVisible(false);

        campaign.reactivate(currentUser, DATE_FORMATTER, TRANSITION_DATE);

        assertTrue(campaign.isActive());
        assertEquals(TRANSITION_DATE, campaign.getActivationDate());
        assertSame(currentUser, ReflectionTestUtils.getField(campaign, "approvedBy"));
        assertEquals(Boolean.TRUE, ReflectionTestUtils.getField(campaign, "isVisible"));
        assertNull(campaign.getClosureDate());
        assertNull(ReflectionTestUtils.getField(campaign, "closedBy"));
    }

    @Test
    void deletionRejectsPendingCampaignAndLeavesItVisible() {
        final SmsCampaign campaign = pendingCampaign(SmsCampaignTriggerType.DIRECT);

        assertErrorCode("error.msg.campaign.must.be.closed", campaign::delete);

        assertTrue(campaign.isPending());
        assertEquals(Boolean.TRUE, ReflectionTestUtils.getField(campaign, "isVisible"));
    }

    @Test
    void deletionHidesClosedCampaignAndPreservesStatus() {
        final SmsCampaign campaign = closedCampaign();

        campaign.delete();

        assertTrue(campaign.isClosed());
        assertEquals(Boolean.FALSE, ReflectionTestUtils.getField(campaign, "isVisible"));
    }

    private SmsCampaign pendingCampaign(final SmsCampaignTriggerType triggerType) {
        return SmsCampaign.createNew("Reminder", CampaignType.SMS.getValue(), triggerType.getValue(), null, 1L, "{}", "Hello",
                ORIGINAL_DATE, originalUser, null, null, false);
    }

    private SmsCampaign activeCampaign(final SmsCampaignTriggerType triggerType) {
        final SmsCampaign campaign = pendingCampaign(triggerType);
        campaign.activate(originalUser, DATE_FORMATTER, ORIGINAL_DATE);
        return campaign;
    }

    private SmsCampaign closedCampaign() {
        final SmsCampaign campaign = activeCampaign(SmsCampaignTriggerType.DIRECT);
        campaign.close(originalUser, DATE_FORMATTER, ORIGINAL_DATE);
        return campaign;
    }

    private static void assertErrorCode(final String code, final Executable operation) {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class, operation);
        assertEquals(List.of(code), exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList());
    }
}
