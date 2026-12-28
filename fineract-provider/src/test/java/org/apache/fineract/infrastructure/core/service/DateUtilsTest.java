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
package org.apache.fineract.infrastructure.core.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.MonthDay;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.TimeZone;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.serialization.GoogleGsonSerializerHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class DateUtilsTest {

    @BeforeEach
    public void init() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2022, 6, 12))));
    }

    @AfterEach
    public void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @ValueSource(strings = { "yyyy-MM-dd]", "dd/MM/yyyy", "yyyy-mm-dd" })
    void invalidPatternMismatchedInputAndMissingMonthProduceValidationErrors(String pattern) {
        String date = "2020-10-25";
        assertThrows(PlatformApiDataValidationException.class, () -> DateUtils.parseLocalDate(date, pattern));
        assertThrows(PlatformApiDataValidationException.class,
                () -> DateUtils.convertDateTimeStringToLocalDateTime(date, pattern, "en", LocalTime.MIN));
        assertThrows(PlatformApiDataValidationException.class,
                () -> DateUtils.convertDateTimeStringToOffsetDateTime(date, pattern, "en", LocalTime.MIN));
    }

    @Test
    void dateOnlyFiltersUseTheRequestedFallbackTime() {
        LocalDateTime endOfDay = LocalDate.of(2020, 10, 25).atTime(LocalTime.MAX);
        assertEquals(endOfDay, DateUtils.convertDateTimeStringToLocalDateTime("2020-10-25", "yyyy-MM-dd", "en", LocalTime.MAX));
        assertEquals(endOfDay.atOffset(ZoneOffset.UTC),
                DateUtils.convertDateTimeStringToOffsetDateTime("2020-10-25", "yyyy-MM-dd", "en", LocalTime.MAX));
    }

    @Test
    public void getSystemZoneIdTest() {
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+02:00"));
        assertEquals("GMT+02:00", DateUtils.getSystemZoneId().getId());
    }

    @Test
    public void getDateTimeZoneOfTenant() {
        assertEquals(ZoneId.of("Asia/Kolkata"), DateUtils.getDateTimeZoneOfTenant());
    }

    @Test
    public void getLocalDateOfTenant() {
        assertTrue(DateUtils.isEqualTenantDate(LocalDate.now(ZoneId.of("Asia/Kolkata"))));
    }

    @Test
    public void getLocalDateTimeOfTenant() {
        assertTrue(DateUtils.isEqualTenantDateTime(LocalDateTime.now(ZoneId.of("Asia/Kolkata")), ChronoUnit.SECONDS));
    }

    @Test
    public void getOffsetDateTimeOfTenant() {
        assertTrue(DateUtils.isEqualTenantDateTime(OffsetDateTime.now(ZoneId.of("Asia/Kolkata")), ChronoUnit.SECONDS));
    }

    @Test
    public void getLocalDateTimeOfSystem() {
        assertTrue(DateUtils.isEqualSystemDateTime(LocalDateTime.now(ZoneId.systemDefault()), ChronoUnit.SECONDS));
    }

    @Test
    public void isDateInTheFuture() {
        assertFalse(DateUtils.isDateInTheFuture(LocalDate.of(2022, 6, 11)));
        assertFalse(DateUtils.isDateInTheFuture(LocalDate.of(2022, 6, 12)));
        assertTrue(DateUtils.isDateInTheFuture(LocalDate.of(2022, 6, 13)));
    }

    @Test
    public void getBusinesLocalDate() {
        assertTrue(DateUtils.isEqualBusinessDate(LocalDate.of(2022, 6, 12)));
    }

    @Test
    public void localDateParameterStillAcceptsDateOnlyRequest() {
        final JsonCommand command = commandFromJson("""
                {"transactionDate":"27 July 2026","dateFormat":"dd MMMM yyyy","locale":"en"}
                """);

        assertEquals(LocalDate.of(2026, 7, 27), command.localDateValueOfParameterNamed("transactionDate"));
    }

    @Test
    public void offsetTimeParameterPreservesPositiveOffset() {
        final JsonCommand command = commandFromJson("""
                {"transactionTime":"14:30:00+05:30"}
                """);

        assertEquals(OffsetTime.of(14, 30, 0, 0, ZoneOffset.ofHoursMinutes(5, 30)),
                command.offsetTimeValueOfParameterNamed("transactionTime"));
    }

    @Test
    public void offsetTimeParameterPreservesNegativeOffset() {
        final JsonCommand command = commandFromJson("""
                {"transactionTime":"04:15:30-04:00"}
                """);

        assertEquals(OffsetTime.of(4, 15, 30, 0, ZoneOffset.ofHours(-4)), command.offsetTimeValueOfParameterNamed("transactionTime"));
    }

    @Test
    public void offsetTimeParameterAcceptsUtcTime() {
        final JsonCommand command = commandFromJson("""
                {"transactionTime":"09:00:00Z"}
                """);

        assertEquals(OffsetTime.of(9, 0, 0, 0, ZoneOffset.UTC), command.offsetTimeValueOfParameterNamed("transactionTime"));
    }

    @Test
    public void offsetTimeParameterReturnsNullWhenOmitted() {
        final JsonCommand command = commandFromJson("""
                {"transactionDate":"27 July 2026","dateFormat":"dd MMMM yyyy","locale":"en"}
                """);

        assertNull(command.offsetTimeValueOfParameterNamed("transactionTime"));
    }

    @Test
    public void offsetTimeParameterReturnsNullWhenJsonNull() {
        final JsonCommand command = commandFromJson("""
                {"transactionTime":null}
                """);

        assertNull(command.offsetTimeValueOfParameterNamed("transactionTime"));
    }

    @Test
    public void offsetTimeParameterRejectsOffsetlessTime() {
        final JsonCommand command = commandFromJson("""
                {"transactionTime":"14:30:00"}
                """);

        assertThrows(PlatformApiDataValidationException.class, () -> command.offsetTimeValueOfParameterNamed("transactionTime"));
    }

    @Test
    public void offsetTimeParameterRejectsInvalidTime() {
        final JsonCommand command = commandFromJson("""
                {"transactionTime":"invalid"}
                """);

        assertThrows(PlatformApiDataValidationException.class, () -> command.offsetTimeValueOfParameterNamed("transactionTime"));
    }

    @Test
    public void offsetTimeSerializesAsIsoOffsetTimeString() {
        final String json = GoogleGsonSerializerHelper.createSimpleGson()
                .toJson(Map.of("transactionTime", OffsetTime.of(9, 0, 0, 0, ZoneOffset.UTC)));

        assertEquals("{\"transactionTime\":\"09:00:00Z\"}", json);
    }

    private JsonCommand commandFromJson(final String json) {
        return JsonCommand.fromJsonElement(null, JsonParser.parseString(json), new FromJsonHelper());
    }

    // --- safeMonthDay (clamps day to last valid day of month for current business year) ---

    @Test
    public void safeMonthDay_validDay_returnsSameMonthDay() {
        assertEquals(MonthDay.of(1, 15), DateUtils.safeMonthDay(1, 15));
        assertEquals(MonthDay.of(3, 31), DateUtils.safeMonthDay(3, 31));
        assertEquals(MonthDay.of(4, 30), DateUtils.safeMonthDay(4, 30));
        assertEquals(MonthDay.of(12, 31), DateUtils.safeMonthDay(12, 31));
    }

    @Test
    public void safeMonthDay_february29_inNonLeapYear_clampedTo28() {
        // business date initialized to 2022-06-12 (non-leap year) in @BeforeEach
        assertEquals(MonthDay.of(2, 28), DateUtils.safeMonthDay(2, 29));
    }

    @Test
    public void safeMonthDay_february30_inNonLeapYear_clampedTo28() {
        assertEquals(MonthDay.of(2, 28), DateUtils.safeMonthDay(2, 30));
    }

    @Test
    public void safeMonthDay_february31_inNonLeapYear_clampedTo28() {
        assertEquals(MonthDay.of(2, 28), DateUtils.safeMonthDay(2, 31));
    }

    @Test
    public void safeMonthDay_february29_inLeapYear_preserved() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 6, 12))));
        assertEquals(MonthDay.of(2, 29), DateUtils.safeMonthDay(2, 29));
    }

    @Test
    public void safeMonthDay_february30_inLeapYear_clampedTo29() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 6, 12))));
        assertEquals(MonthDay.of(2, 29), DateUtils.safeMonthDay(2, 30));
    }

    @Test
    public void safeMonthDay_february31_inLeapYear_clampedTo29() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2024, 6, 12))));
        assertEquals(MonthDay.of(2, 29), DateUtils.safeMonthDay(2, 31));
    }

    @Test
    public void safeMonthDay_april31_clampedTo30() {
        assertEquals(MonthDay.of(4, 30), DateUtils.safeMonthDay(4, 31));
    }

    @Test
    public void safeMonthDay_june31_clampedTo30() {
        assertEquals(MonthDay.of(6, 30), DateUtils.safeMonthDay(6, 31));
    }

    @Test
    public void safeMonthDay_november31_clampedTo30() {
        assertEquals(MonthDay.of(11, 30), DateUtils.safeMonthDay(11, 31));
    }

    @Test
    public void safeMonthDay_firstDayOfMonth_preserved() {
        assertEquals(MonthDay.of(2, 1), DateUtils.safeMonthDay(2, 1));
        assertEquals(MonthDay.of(7, 1), DateUtils.safeMonthDay(7, 1));
    }
}
