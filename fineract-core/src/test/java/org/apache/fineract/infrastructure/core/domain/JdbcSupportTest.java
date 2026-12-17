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
package org.apache.fineract.infrastructure.core.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdbcSupportTest {

    private static final LocalDateTime WALL_CLOCK = LocalDateTime.of(2026, 12, 14, 10, 30, 15);
    private static final ZoneId TENANT_ZONE = ZoneId.of("Asia/Kolkata");

    @BeforeEach
    void setup() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", TENANT_ZONE.getId(), null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void toZonedDateTimeKeepsLocalTimeInTenantZone() {
        ZonedDateTime result = JdbcSupport.toZonedDateTime(Timestamp.valueOf(WALL_CLOCK));
        assertEquals(WALL_CLOCK, result.toLocalDateTime());
        assertEquals(TENANT_ZONE, result.getZone());
    }

    @Test
    void toZonedDateTimeReturnsNullForNull() {
        assertNull(JdbcSupport.toZonedDateTime((Timestamp) null));
    }

    @Test
    void toLocalDateFromDateKeepsDate() {
        LocalDate result = JdbcSupport.toLocalDate(Date.valueOf("2026-12-15"));
        assertEquals(LocalDate.of(2026, 12, 15), result);
    }

    @Test
    void toLocalDateReturnsNullForNull() {
        assertNull(JdbcSupport.toLocalDate((Date) null));
    }

    @Test
    void toLocalTimeKeepsTime() {
        LocalTime resultOfTime = JdbcSupport.toLocalTime(Time.valueOf(WALL_CLOCK.toLocalTime()));
        LocalTime resultOfTimestamp = JdbcSupport.toLocalTime(Timestamp.valueOf(WALL_CLOCK));
        assertEquals(WALL_CLOCK.toLocalTime(), resultOfTime);
        assertEquals(WALL_CLOCK.toLocalTime(), resultOfTimestamp);
    }

    @Test
    void toLocalTimeReturnsNullForNull() {
        assertNull(JdbcSupport.toLocalTime((Time) null));
        assertNull(JdbcSupport.toLocalTime((Timestamp) null));
    }

    @Test
    void toOffsetDateTimeConvertsFromSystemZoneToTenantOffset() {
        OffsetDateTime result = JdbcSupport.toOffsetDateTime(Timestamp.valueOf(WALL_CLOCK));
        ZonedDateTime expected = WALL_CLOCK.atZone(DateUtils.getSystemZoneId()).withZoneSameInstant(TENANT_ZONE);
        assertEquals(expected.toOffsetDateTime(), result);
    }

    @Test
    void toOffsetDateTimeReturnsNullForNull() {
        assertNull(JdbcSupport.toOffsetDateTime(null));
    }

    @Test
    void defaultToNullIfZero() {
        assertNull(JdbcSupport.defaultToNullIfZero(0));
        assertNull(JdbcSupport.defaultToNullIfZero(0L));
        assertNull(JdbcSupport.defaultToNullIfZero(new BigDecimal("0.00")));
        assertNull(JdbcSupport.defaultToNullIfZero((Integer) null));
        assertNull(JdbcSupport.defaultToNullIfZero((Long) null));
        assertNull(JdbcSupport.defaultToNullIfZero((BigDecimal) null));
        assertEquals(5, JdbcSupport.defaultToNullIfZero(5));
        assertEquals(5L, JdbcSupport.defaultToNullIfZero(5L));
        assertEquals(new BigDecimal("1.50"), JdbcSupport.defaultToNullIfZero(new BigDecimal("1.50")));
    }

    @Test
    void defaultToZeroIfNull() {
        assertSame(BigDecimal.ZERO, JdbcSupport.defaultToZeroIfNull(null));
        BigDecimal value = new BigDecimal("2.25");
        assertSame(value, JdbcSupport.defaultToZeroIfNull(value));
    }

    @Test
    void resultSetVersionsMatchValueVersions() throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        Timestamp ts = Timestamp.valueOf(WALL_CLOCK);
        when(rs.getTimestamp("ts")).thenReturn(ts);
        when(rs.getDate("d")).thenReturn(Date.valueOf("2026-12-14"));
        when(rs.getBigDecimal("zero")).thenReturn(new BigDecimal("0.00"));
        when(rs.getBigDecimal("missing")).thenReturn(null);

        assertEquals(JdbcSupport.toZonedDateTime(ts), JdbcSupport.getDateTime(rs, "ts"));
        assertEquals(JdbcSupport.toLocalTime(ts), JdbcSupport.getLocalTime(rs, "ts"));
        assertEquals(JdbcSupport.toOffsetDateTime(ts), JdbcSupport.getOffsetDateTime(rs, "ts"));
        assertEquals(LocalDate.of(2026, 12, 14), JdbcSupport.getLocalDate(rs, "d"));
        assertNull(JdbcSupport.getBigDecimalDefaultToNullIfZero(rs, "zero"));
        assertEquals(BigDecimal.ZERO, JdbcSupport.getBigDecimalDefaultToZeroIfNull(rs, "missing"));
    }

}
