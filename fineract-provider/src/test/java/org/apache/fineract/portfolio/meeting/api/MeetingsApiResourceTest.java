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
package org.apache.fineract.portfolio.meeting.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.apache.fineract.command.core.CommandDispatcher;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.fineract.portfolio.calendar.service.CalendarReadPlatformService;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.portfolio.meeting.service.MeetingAttendanceDropdownReadService;
import org.apache.fineract.portfolio.meeting.service.MeetingAttendanceReadService;
import org.apache.fineract.portfolio.meeting.service.MeetingReadService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * {@code GET /v1/{entityType}/{entityId}/meetings} is a list API, so its page is bounded the same way as every other
 * one. See FINERACT-3425, which introduced {@link SearchParameters#pageLimit(Integer)}.
 */
class MeetingsApiResourceTest {

    private static final Long ENTITY_ID = 12L;

    private final MeetingReadService meetingReadService = mock(MeetingReadService.class);

    private final MeetingsApiResource resource = new MeetingsApiResource(meetingReadService, mock(MeetingAttendanceReadService.class),
            mock(MeetingAttendanceDropdownReadService.class), mock(ClientReadPlatformService.class),
            mock(CalendarReadPlatformService.class), mock(CommandDispatcher.class));

    @Test
    void aRequestWithoutALimitAsksForOnePageAndNotForEveryMeeting() {
        resource.retrieveMeetings("clients", ENTITY_ID, null);

        assertThat(limitPassedToTheReadService()).isEqualTo(SearchParameters.DEFAULT_PAGE_LIMIT);
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1, Integer.MIN_VALUE, 101, Integer.MAX_VALUE })
    void aLimitOutsideTheAllowedRangeIsCappedAtTheMaximumPage(final int limit) {
        resource.retrieveMeetings("clients", ENTITY_ID, limit);

        assertThat(limitPassedToTheReadService()).isEqualTo(SearchParameters.MAX_PAGE_LIMIT);
    }

    @Test
    void aLimitInsideTheAllowedRangeIsPassedOn() {
        resource.retrieveMeetings("clients", ENTITY_ID, 25);

        assertThat(limitPassedToTheReadService()).isEqualTo(25);
    }

    @Test
    void theEntityTypeAndIdStillReachTheReadService() {
        resource.retrieveMeetings("clients", ENTITY_ID, 5);

        verify(meetingReadService).retrieveMeetingsByEntity(eq(ENTITY_ID), eq(CalendarEntityType.CLIENTS.getValue()), eq(5));
    }

    private Integer limitPassedToTheReadService() {
        final ArgumentCaptor<Integer> limit = ArgumentCaptor.forClass(Integer.class);
        verify(meetingReadService).retrieveMeetingsByEntity(eq(ENTITY_ID), eq(CalendarEntityType.CLIENTS.getValue()), limit.capture());
        return limit.getValue();
    }
}
