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
package org.apache.fineract.portfolio.calendar.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.portfolio.calendar.domain.CalendarEntityType;
import org.apache.fineract.portfolio.calendar.domain.CalendarType;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link CalendarReadPlatformService#isCalendarAssociatedWithEntity} through the Spring proxy against a real
 * database, so it fails here, as in production, if the method is not transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(CalendarReadPlatformServiceDatabaseTest.TestConfig.class)
class CalendarReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long CALENDAR_ID = 990_901L;
    private static final long OTHER_CALENDAR_ID = 990_902L;
    private static final long GROUP_ID = 990_911L;
    private static final long OTHER_GROUP_ID = 990_912L;
    // created by the Fineract changelog
    private static final long APP_USER_ID = 1L;
    private static final long GROUPS = CalendarEntityType.GROUPS.getValue();
    private static final long CENTERS = CalendarEntityType.CENTERS.getValue();
    // the query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SQL = "Select COUNT(*) from m_calendar_instance ci where ci.entity_id = ? and ci.calendar_id = ? and "
            + " ci.entity_type_enum = ?";

    private final JdbcTemplate jdbcTemplate;
    private final CalendarReadPlatformService calendarReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        CalendarReadPlatformService calendarReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory) {
            return new CalendarReadPlatformServiceImpl(jdbcTemplate, mock(ConfigurationDomainService.class), queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        insertCalendar(CALENDAR_ID);
        insertCalendar(OTHER_CALENDAR_ID);
        insertCalendarInstance(CALENDAR_ID, GROUP_ID, GROUPS);
        insertCalendarInstance(OTHER_CALENDAR_ID, OTHER_GROUP_ID, CENTERS);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_calendar_instance where calendar_id in (?, ?)", CALENDAR_ID, OTHER_CALENDAR_ID);
        jdbcTemplate.update("delete from m_calendar where id in (?, ?)", CALENDAR_ID, OTHER_CALENDAR_ID);
    }

    @Test
    void returnsWhatTheNativeQueryReturns() {
        for (final long entityId : new long[] { GROUP_ID, OTHER_GROUP_ID }) {
            for (final long calendarId : new long[] { CALENDAR_ID, OTHER_CALENDAR_ID }) {
                for (final long entityTypeId : new long[] { GROUPS, CENTERS }) {
                    final Integer nativeCount = jdbcTemplate.queryForObject(NATIVE_SQL, Integer.class, entityId, calendarId, entityTypeId);

                    assertThat(calendarReadPlatformService.isCalendarAssociatedWithEntity(entityId, calendarId, entityTypeId))
                            .as("entity %d, calendar %d, entity type %d", entityId, calendarId, entityTypeId).isEqualTo(nativeCount > 0);
                }
            }
        }
    }

    @Test
    void isAssociatedWhenAllThreeValuesMatch() {
        assertThat(calendarReadPlatformService.isCalendarAssociatedWithEntity(GROUP_ID, CALENDAR_ID, GROUPS)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({ OTHER_GROUP_ID + "," + CALENDAR_ID + ",GROUPS", GROUP_ID + "," + OTHER_CALENDAR_ID + ",GROUPS",
            GROUP_ID + "," + CALENDAR_ID + ",CENTERS" })
    void isNotAssociatedWhenEntityCalendarOrTypeDiffers(final long entityId, final long calendarId, final CalendarEntityType entityType) {
        assertThat(calendarReadPlatformService.isCalendarAssociatedWithEntity(entityId, calendarId, entityType.getValue().longValue()))
                .isFalse();
    }

    @Test
    void isNotAssociatedWhenTheCalendarIsNotSavedYet() {
        // the loan schedule passes a calendar that it has built but not saved, so it has no id
        final Long unsavedCalendarId = null;

        assertThat(jdbcTemplate.queryForObject(NATIVE_SQL, Integer.class, GROUP_ID, unsavedCalendarId, GROUPS)).isZero();
        assertThat(calendarReadPlatformService.isCalendarAssociatedWithEntity(GROUP_ID, unsavedCalendarId, GROUPS)).isFalse();
    }

    private void insertCalendar(final long id) {
        jdbcTemplate.update(
                "insert into m_calendar (id, title, start_date, calendar_type_enum, repeating, created_by, last_modified_by, created_on_utc, "
                        + "last_modified_on_utc) values (?, ?, ?, ?, ?, ?, ?, current_timestamp, current_timestamp)",
                id, "Test calendar " + id, LocalDate.of(2026, 1, 5), CalendarType.COLLECTION.getValue(), false, APP_USER_ID, APP_USER_ID);
    }

    private void insertCalendarInstance(final long calendarId, final long entityId, final long entityTypeId) {
        jdbcTemplate.update("insert into m_calendar_instance (calendar_id, entity_id, entity_type_enum) values (?, ?, ?)", calendarId,
                entityId, entityTypeId);
    }
}
