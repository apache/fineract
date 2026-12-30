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
package org.apache.fineract.infrastructure.campaigns.email.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class EmailCampaignTest {

    private static final LocalDate TRANSITION_DATE = LocalDate.of(2026, 1, 15);
    private static final LocalDate ORIGINAL_DATE = TRANSITION_DATE.minusDays(1);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final AppUser originalUser = mock(AppUser.class);
    private final AppUser currentUser = mock(AppUser.class);

    @Test
    void activationRejectsActiveCampaignWithoutReplacingOriginalApproval() {
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.ACTIVE).setApprovedOnDate(ORIGINAL_DATE)
                .setApprovedBy(originalUser);

        assertErrorCode("error.msg.campaign.already.active", () -> campaign.activate(currentUser, DATE_FORMATTER, TRANSITION_DATE));

        assertTrue(campaign.isActive());
        assertEquals(ORIGINAL_DATE, campaign.getApprovedOnDate());
        assertSame(originalUser, campaign.getApprovedBy());
    }

    @Test
    void activationRecordsApprovalAndMovesPendingCampaignToActive() {
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.PENDING);

        campaign.activate(currentUser, DATE_FORMATTER, TRANSITION_DATE);

        assertTrue(campaign.isActive());
        assertEquals(TRANSITION_DATE, campaign.getApprovedOnDate());
        assertSame(currentUser, campaign.getApprovedBy());
    }

    @Test
    void closureRejectsClosedCampaignWithoutReplacingOriginalClosure() {
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.CLOSED).setClosureDate(ORIGINAL_DATE)
                .setClosedBy(originalUser);

        assertErrorCode("error.msg.campaign.already.closed", () -> campaign.close(currentUser, DATE_FORMATTER, TRANSITION_DATE));

        assertTrue(campaign.isClosed());
        assertEquals(ORIGINAL_DATE, campaign.getClosureDate());
        assertSame(originalUser, campaign.getClosedBy());
    }

    @Test
    void closureRecordsClosureAndClearsScheduledTriggers() {
        final LocalDateTime lastTrigger = ORIGINAL_DATE.atStartOfDay();
        final LocalDateTime nextTrigger = TRANSITION_DATE.plusDays(1).atStartOfDay();
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.ACTIVE).setCampaignType(EmailCampaignType.SCHEDULE.getValue())
                .setLastTriggerDate(lastTrigger).setNextTriggerDate(nextTrigger);

        campaign.close(currentUser, DATE_FORMATTER, TRANSITION_DATE);

        assertTrue(campaign.isClosed());
        assertEquals(TRANSITION_DATE, campaign.getClosureDate());
        assertSame(currentUser, campaign.getClosedBy());
        assertNull(campaign.getLastTriggerDate());
        assertNull(campaign.getNextTriggerDate());
    }

    @Test
    void reactivationRejectsCampaignThatIsNotClosedWithoutChangingIt() {
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.ACTIVE).setApprovedOnDate(ORIGINAL_DATE)
                .setApprovedBy(originalUser).setVisible(false);

        assertErrorCode("error.msg.campaign.must.be.closed", () -> campaign.reactivate(currentUser, DATE_FORMATTER, TRANSITION_DATE));

        assertTrue(campaign.isActive());
        assertEquals(ORIGINAL_DATE, campaign.getApprovedOnDate());
        assertSame(originalUser, campaign.getApprovedBy());
        assertFalse(campaign.isVisible());
    }

    @Test
    void reactivationRecordsApprovalAndMakesClosedCampaignVisible() {
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.CLOSED).setVisible(false);

        campaign.reactivate(currentUser, DATE_FORMATTER, TRANSITION_DATE);

        assertTrue(campaign.isActive());
        assertEquals(TRANSITION_DATE, campaign.getApprovedOnDate());
        assertSame(currentUser, campaign.getApprovedBy());
        assertTrue(campaign.isVisible());
    }

    @Test
    void deletionRejectsPendingCampaignAndLeavesItVisible() {
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.PENDING);

        assertErrorCode("error.msg.campaign.must.be.closed", campaign::delete);

        assertTrue(campaign.isPending());
        assertTrue(campaign.isVisible());
    }

    @Test
    void deletionHidesClosedCampaignAndPreservesStatus() {
        final EmailCampaign campaign = campaignWithStatus(EmailCampaignStatus.CLOSED);

        campaign.delete();

        assertTrue(campaign.isClosed());
        assertFalse(campaign.isVisible());
    }

    private static EmailCampaign campaignWithStatus(final EmailCampaignStatus status) {
        return new EmailCampaign().setStatus(status.getValue()).setVisible(true);
    }

    private static void assertErrorCode(final String code, final Executable operation) {
        final PlatformApiDataValidationException exception = assertThrows(PlatformApiDataValidationException.class, operation);
        assertEquals(List.of(code), exception.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList());
    }
}
