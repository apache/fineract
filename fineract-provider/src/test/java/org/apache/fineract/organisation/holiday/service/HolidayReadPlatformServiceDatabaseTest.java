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
package org.apache.fineract.organisation.holiday.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.holiday.data.HolidayData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link HolidayReadPlatformService#retrieveAllHolidaysBySearchParamerters} through the Spring proxy against a
 * real database, so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is
 * not transactional, and checks that it returns what the native query it replaced returns.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(HolidayReadPlatformServiceDatabaseTest.TestConfig.class)
class HolidayReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long HEAD_OFFICE_ID = 1L;
    private static final long OTHER_OFFICE_ID = 990_501L;
    private static final long REPUBLIC_DAY_ID = 990_511L;
    private static final long MARCH_BREAK_ID = 990_512L;
    private static final long INDEPENDENCE_DAY_ID = 990_513L;
    private static final long OTHER_OFFICE_HOLIDAY_ID = 990_514L;
    // the search query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SQL = "select h.id as id, h.name as name, h.description as description, h.from_date as fromDate, "
            + "h.to_date as toDate, h.repayments_rescheduled_to as repaymentsScheduleTO, h.rescheduling_type as reschedulingType, "
            + "h.status_enum as statusEnum from m_holiday h join m_holiday_office hf on h.id = hf.holiday_id and hf.office_id = ? ";
    private static final RowMapper<HolidayData> NATIVE_MAPPER = (rs, rowNum) -> new HolidayData().setId(rs.getLong("id"))
            .setName(rs.getString("name")).setDescription(rs.getString("description")).setFromDate(JdbcSupport.getLocalDate(rs, "fromDate"))
            .setToDate(JdbcSupport.getLocalDate(rs, "toDate"))
            .setRepaymentsRescheduledTo(JdbcSupport.getLocalDate(rs, "repaymentsScheduleTO"))
            .setStatus(HolidayEnumerations.holidayStatusType(JdbcSupport.getInteger(rs, "statusEnum")))
            .setReschedulingType(JdbcSupport.getInteger(rs, "reschedulingType"));

    private final JdbcTemplate jdbcTemplate;
    private final HolidayReadPlatformService holidayReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        HolidayReadPlatformService holidayReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory) {
            return new HolidayReadPlatformServiceImpl(mock(PlatformSecurityContext.class), jdbcTemplate, queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("insert into m_office (id, parent_id, hierarchy, name, opening_date) values (?, ?, ?, ?, ?)", OTHER_OFFICE_ID,
                HEAD_OFFICE_ID, "." + OTHER_OFFICE_ID + ".", "Holiday test office", Date.valueOf("2020-01-01"));
        insertHoliday(REPUBLIC_DAY_ID, "Republic Day test", "2026-01-26", "2026-01-26", "2026-01-27", 300, "National holiday", 1);
        insertHoliday(MARCH_BREAK_ID, "March break test", "2026-03-01", "2026-03-05", null, 100, null, 2);
        insertHoliday(INDEPENDENCE_DAY_ID, "Independence Day test", "2026-08-15", "2026-08-15", null, 300, null, 2);
        insertHoliday(OTHER_OFFICE_HOLIDAY_ID, "Other office test", "2026-03-02", "2026-03-03", null, 300, null, 2);
        linkHoliday(REPUBLIC_DAY_ID, HEAD_OFFICE_ID);
        linkHoliday(MARCH_BREAK_ID, HEAD_OFFICE_ID);
        linkHoliday(MARCH_BREAK_ID, OTHER_OFFICE_ID);
        linkHoliday(INDEPENDENCE_DAY_ID, HEAD_OFFICE_ID);
        linkHoliday(OTHER_OFFICE_HOLIDAY_ID, OTHER_OFFICE_ID);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_holiday_office where holiday_id between ? and ?", REPUBLIC_DAY_ID, OTHER_OFFICE_HOLIDAY_ID);
        jdbcTemplate.update("delete from m_holiday where id between ? and ?", REPUBLIC_DAY_ID, OTHER_OFFICE_HOLIDAY_ID);
        jdbcTemplate.update("delete from m_office where id = ?", OTHER_OFFICE_ID);
    }

    @Test
    void returnsEmptyListWhenOfficeIdIsNull() {
        assertEquals(List.of(), holidayReadPlatformService.retrieveAllHolidaysBySearchParamerters(null, null, null));
        assertEquals(nativeSearch(null, null, null), holidayReadPlatformService.retrieveAllHolidaysBySearchParamerters(null, null, null));
    }

    @Test
    void returnsAllHolidaysOfTheOfficeWithoutDates() {
        assertSearch(HEAD_OFFICE_ID, null, null, REPUBLIC_DAY_ID, MARCH_BREAK_ID, INDEPENDENCE_DAY_ID);
    }

    @Test
    void returnsOnlyTheHolidaysOfTheGivenOffice() {
        assertSearch(OTHER_OFFICE_ID, null, null, MARCH_BREAK_ID, OTHER_OFFICE_HOLIDAY_ID);
    }

    @Test
    void keepsHolidaysStartingOnOrAfterTheFromDate() {
        assertSearch(HEAD_OFFICE_ID, LocalDate.of(2026, 3, 1), null, MARCH_BREAK_ID, INDEPENDENCE_DAY_ID);
    }

    @Test
    void keepsHolidaysEndingOnOrBeforeTheToDate() {
        assertSearch(HEAD_OFFICE_ID, null, LocalDate.of(2026, 3, 5), REPUBLIC_DAY_ID, MARCH_BREAK_ID);
    }

    @Test
    void keepsHolidaysInsideBothDates() {
        assertSearch(HEAD_OFFICE_ID, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 3, 5), MARCH_BREAK_ID);
    }

    @Test
    void mapsEveryColumnOfTheHoliday() {
        final HolidayData republicDay = search(HEAD_OFFICE_ID, null, null).stream().filter(holiday -> holiday.getId() == REPUBLIC_DAY_ID)
                .findFirst().orElseThrow();

        assertEquals("Republic Day test", republicDay.getName());
        assertEquals("National holiday", republicDay.getDescription());
        assertEquals(LocalDate.of(2026, 1, 26), republicDay.getFromDate());
        assertEquals(LocalDate.of(2026, 1, 26), republicDay.getToDate());
        assertEquals(LocalDate.of(2026, 1, 27), republicDay.getRepaymentsRescheduledTo());
        assertEquals(300L, republicDay.getStatus().getId());
        assertEquals(1, republicDay.getReschedulingType());
    }

    private void assertSearch(final long officeId, final LocalDate fromDate, final LocalDate toDate, final Long... expectedIds) {
        final List<HolidayData> holidays = search(officeId, fromDate, toDate);

        assertEquals(nativeSearch(officeId, fromDate, toDate), holidays);
        assertEquals(List.of(expectedIds), holidays.stream().map(HolidayData::getId).filter(id -> id >= REPUBLIC_DAY_ID).toList());
    }

    private List<HolidayData> search(final long officeId, final LocalDate fromDate, final LocalDate toDate) {
        return sortedById(holidayReadPlatformService.retrieveAllHolidaysBySearchParamerters(officeId, fromDate, toDate));
    }

    // the native query with its date filters, built as before; dates are bound as DATE values here
    private List<HolidayData> nativeSearch(final Long officeId, final LocalDate fromDate, final LocalDate toDate) {
        String sql = NATIVE_SQL;
        final List<Object> parameters = new ArrayList<>();
        parameters.add(officeId);
        if (fromDate != null || toDate != null) {
            sql += "and ";
            if (fromDate != null) {
                sql += "h.from_Date >= ? ";
                parameters.add(Date.valueOf(fromDate));
            }
            if (toDate != null) {
                sql += fromDate != null ? "and " : "";
                sql += "h.to_date <= ? ";
                parameters.add(Date.valueOf(toDate));
            }
        }
        return sortedById(jdbcTemplate.query(sql, NATIVE_MAPPER, parameters.toArray()));
    }

    private static List<HolidayData> sortedById(final Collection<HolidayData> holidays) {
        return holidays.stream().sorted(Comparator.comparing(HolidayData::getId)).toList();
    }

    private void insertHoliday(final long id, final String name, final String fromDate, final String toDate,
            final String repaymentsRescheduledTo, final int status, final String description, final int reschedulingType) {
        jdbcTemplate.update(
                "insert into m_holiday (id, name, from_date, to_date, repayments_rescheduled_to, status_enum, processed, description, "
                        + "rescheduling_type) values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, name, Date.valueOf(fromDate), Date.valueOf(toDate),
                repaymentsRescheduledTo == null ? null : Date.valueOf(repaymentsRescheduledTo), status, false, description,
                reschedulingType);
    }

    private void linkHoliday(final long holidayId, final long officeId) {
        jdbcTemplate.update("insert into m_holiday_office (holiday_id, office_id) values (?, ?)", holidayId, officeId);
    }
}
