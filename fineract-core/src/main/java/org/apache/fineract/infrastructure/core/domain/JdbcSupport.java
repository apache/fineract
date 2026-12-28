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

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.springframework.jdbc.support.JdbcUtils;

/**
 * Support for retrieving possibly null values from jdbc recordset delegating to springs {@link JdbcUtils} where
 * possible.
 */
public final class JdbcSupport {

    private JdbcSupport() {}

    public static ZonedDateTime toZonedDateTime(final Timestamp timestamp) {
        return timestamp == null ? null : ZonedDateTime.of(timestamp.toLocalDateTime(), DateUtils.getDateTimeZoneOfTenant());
    }

    public static ZonedDateTime getDateTime(final ResultSet rs, final String columnName) throws SQLException {
        final Timestamp dateValue = rs.getTimestamp(columnName);
        return toZonedDateTime(dateValue);
    }

    public static LocalDate toLocalDate(final Date date) {
        return date == null ? null : date.toLocalDate();
    }

    public static LocalDate getLocalDate(final ResultSet rs, final String columnName) throws SQLException {
        final Date dateValue = rs.getDate(columnName);
        return toLocalDate(dateValue);
    }

    public static LocalTime toLocalTime(final Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime().toLocalTime();
    }

    public static LocalTime toLocalTime(final Time time) {
        return time == null ? null : time.toLocalTime();
    }

    public static LocalTime getLocalTime(final ResultSet rs, final String columnName) throws SQLException {
        final Timestamp timeValue = rs.getTimestamp(columnName);
        return toLocalTime(timeValue);
    }

    public static Long getLong(final ResultSet rs, final String columnName) throws SQLException {
        return (Long) JdbcUtils.getResultSetValue(rs, rs.findColumn(columnName), Long.class);
    }

    public static Integer getInteger(final ResultSet rs, final String columnName) throws SQLException {
        return (Integer) JdbcUtils.getResultSetValue(rs, rs.findColumn(columnName), Integer.class);
    }

    public static Boolean getBoolean(final ResultSet rs, final String columnName) throws SQLException {
        return (Boolean) JdbcUtils.getResultSetValue(rs, rs.findColumn(columnName), Boolean.class);
    }

    public static Integer getIntegerDefaultToNullIfZero(final ResultSet rs, final String columnName) throws SQLException {
        final Integer value = (Integer) JdbcUtils.getResultSetValue(rs, rs.findColumn(columnName), Integer.class);
        return defaultToNullIfZero(value);
    }

    public static Long getLongDefaultToNullIfZero(final ResultSet rs, final String columnName) throws SQLException {
        final Long value = (Long) JdbcUtils.getResultSetValue(rs, rs.findColumn(columnName), Long.class);
        return defaultToNullIfZero(value);
    }

    public static Integer defaultToNullIfZero(final Integer value) {
        Integer result = value;
        if (result != null && Integer.valueOf(0).equals(value)) {
            result = null;
        }
        return result;
    }

    public static Long defaultToNullIfZero(final Long value) {
        Long result = value;
        if (result != null && Long.valueOf(0).equals(value)) {
            result = null;
        }
        return result;
    }

    public static BigDecimal getBigDecimalDefaultToZeroIfNull(final ResultSet rs, final String columnName) throws SQLException {
        final BigDecimal value = rs.getBigDecimal(columnName);
        return defaultToZeroIfNull(value);
    }

    public static BigDecimal defaultToZeroIfNull(final BigDecimal value) {
        BigDecimal result = BigDecimal.ZERO;
        if (value != null) {
            result = value;
        }
        return result;
    }

    public static BigDecimal getBigDecimalDefaultToNullIfZero(final ResultSet rs, final String columnName) throws SQLException {
        final BigDecimal value = rs.getBigDecimal(columnName);
        return defaultToNullIfZero(value);
    }

    public static BigDecimal defaultToNullIfZero(final BigDecimal value) {
        BigDecimal result = value;
        if (value != null && BigDecimal.ZERO.compareTo(value) == 0) {
            result = null;
        }
        return result;
    }

    public static OffsetDateTime toOffsetDateTime(final Timestamp timestamp) {
        if (timestamp != null) {
            OffsetDateTime offsetDateTimeAtUTC = OffsetDateTime.of(timestamp.toLocalDateTime(),
                    DateUtils.getSystemZoneId().getRules().getOffset(timestamp.toLocalDateTime()));
            return offsetDateTimeAtUTC
                    .withOffsetSameInstant(DateUtils.getDateTimeZoneOfTenant().getRules().getOffset(offsetDateTimeAtUTC.toInstant()));
        }
        return null;
    }

    public static OffsetDateTime getOffsetDateTime(final ResultSet rs, final String columnName) throws SQLException {
        final Timestamp timestamp = rs.getTimestamp(columnName);
        return toOffsetDateTime(timestamp);
    }
}
