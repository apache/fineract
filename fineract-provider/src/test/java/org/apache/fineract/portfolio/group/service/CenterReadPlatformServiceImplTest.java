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
package org.apache.fineract.portfolio.group.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.portfolio.group.data.CenterData;
import org.apache.fineract.portfolio.group.domain.GroupingTypeStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class CenterReadPlatformServiceImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private ConfigurationDomainService configurationDomainService;
    @InjectMocks
    private CenterReadPlatformServiceImpl service;

    @Test
    void filtersByCenterStatusWhenMeetingDateIsProvided() {
        LocalDate meetingDate = LocalDate.of(2026, 3, 10);
        service.retriveAllCentersByMeetingDate(12L, meetingDate, 34L, "active");

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).query(sql.capture(), ArgumentMatchers.<RowMapper<CenterData>>any(), arguments.capture());

        assertThat(sql.getValue()).containsSubsequence("ce.status_enum as statusEnum", "WHERE", "g.office_id = ?", "g.staff_id = ?",
                "lrs.duedate <= ?", "ce.status_enum = ?", "group by", "ce.status_enum").doesNotContain("g.status_enum");
        assertThat(arguments.getValue()).containsExactly(meetingDate, meetingDate, meetingDate, meetingDate, meetingDate, meetingDate, 12L,
                34L, meetingDate, GroupingTypeStatus.ACTIVE.getValue());
    }
}
