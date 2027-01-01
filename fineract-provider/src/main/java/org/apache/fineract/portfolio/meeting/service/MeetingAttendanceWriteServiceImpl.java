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
package org.apache.fineract.portfolio.meeting.service;

import static java.util.Objects.requireNonNull;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.fineract.portfolio.meeting.data.MeetingAttendanceUpdateRequest;
import org.apache.fineract.portfolio.meeting.data.MeetingAttendanceUpdateResponse;
import org.apache.fineract.portfolio.meeting.domain.Meeting;
import org.apache.fineract.portfolio.meeting.domain.MeetingAttendance;
import org.apache.fineract.portfolio.meeting.domain.MeetingRepository;
import org.apache.fineract.portfolio.meeting.exception.MeetingNotFoundException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
@ConditionalOnMissingBean(value = MeetingAttendanceWriteService.class, ignored = MeetingAttendanceWriteServiceImpl.class)
public class MeetingAttendanceWriteServiceImpl implements MeetingAttendanceWriteService {

    private final MeetingRepository meetingRepository;
    private final MeetingWriteServiceImpl writeService;

    @Override
    public MeetingAttendanceUpdateResponse updateMeetingAttendance(final MeetingAttendanceUpdateRequest request) {
        var meeting = meetingRepository.findById(request.getId()).orElseThrow(() -> new MeetingNotFoundException(request.getId()));
        var clientsAttendance = writeService.getClientsAttendance(meeting, request.getMeetingAttendance());
        updateAttendance(meeting, clientsAttendance);

        meetingRepository.saveAndFlush(meeting);

        var groupId = CalendarEntityType.isGroup(meeting.getCalendarInstance().getEntityTypeId())
                ? meeting.getCalendarInstance().getEntityId()
                : null;

        return MeetingAttendanceUpdateResponse.builder().entityId(meeting.getId()).groupId(groupId).build();
    }

    private void updateAttendance(Meeting meeting, Set<MeetingAttendance> clientsAttendance) {
        var result = new ArrayList<MeetingAttendance>();

        // TODO: never use "goto" statemements... ever; leaving it here, because the whole class will eventually
        // disappear
        updateAttendanceLoop: for (var clientAttendance : clientsAttendance) {
            if (meeting.getClientsAttendance() == null) {
                meeting.setClientsAttendance(new HashSet<>());
            }
            for (var clientAttendanceOriginal : meeting.getClientsAttendance()) {
                if (requireNonNull(clientAttendanceOriginal.getClient().getId()).equals(clientAttendance.getClient().getId())) {
                    if (!clientAttendance.getAttendanceTypeId().equals(clientAttendanceOriginal.getAttendanceTypeId())) {
                        clientAttendanceOriginal.setAttendanceTypeId(clientAttendance.getAttendanceTypeId());
                    }
                    continue updateAttendanceLoop;
                }
            }

            result.add(clientAttendance);
        }

        if (!result.isEmpty()) {
            meeting.getClientsAttendance().addAll(result);
        }
    }
}
