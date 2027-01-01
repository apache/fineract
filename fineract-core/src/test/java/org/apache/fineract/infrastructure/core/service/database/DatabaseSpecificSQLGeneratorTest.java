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
package org.apache.fineract.infrastructure.core.service.database;

import java.sql.Array;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

public class DatabaseSpecificSQLGeneratorTest {

    private final DatabaseTypeResolver databaseTypeResolver = Mockito.mock(DatabaseTypeResolver.class);
    private final RoutingDataSource dataSource = Mockito.mock(RoutingDataSource.class);
    private final DatabaseSpecificSQLGenerator databaseSpecificSQLGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver,
            dataSource);

    @Test
    public void testCountQueryResultOnEmptyString() {
        String sql = "";
        String countQuery = databaseSpecificSQLGenerator.countQueryResult(sql);
        Assertions.assertEquals("SELECT COUNT(*) FROM () AS temp", countQuery);
    }

    @Test
    public void testCountQueryResultOnSqlWithoutLimitOrOffset() {
        String sql = "SELECT 1 FROM test_table WHERE asd=2";
        String countQuery = databaseSpecificSQLGenerator.countQueryResult(sql);
        Assertions.assertEquals("SELECT COUNT(*) FROM (" + sql + ") AS temp", countQuery);
    }

    @Test
    public void testCountQueryResultOnSqlWithLimit() {
        String sql = "SELECT 1 FROM test_table WHERE asd=2 LIMIT 2";
        String countQuery = databaseSpecificSQLGenerator.countQueryResult(sql);
        Assertions.assertEquals("SELECT COUNT(*) FROM (SELECT 1 FROM test_table WHERE asd=2) AS temp", countQuery);
    }

    @Test
    public void testCountQueryResultOnSqlWithOffset() {
        String sql = "SELECT 1 FROM test_table WHERE asd=2 OFFSET 2";
        String countQuery = databaseSpecificSQLGenerator.countQueryResult(sql);
        Assertions.assertEquals("SELECT COUNT(*) FROM (SELECT 1 FROM test_table WHERE asd=2) AS temp", countQuery);
    }

    @Test
    public void testCountQueryResultOnSqlWithLimitAndOffset() {
        String sql = "SELECT 1 FROM test_table WHERE asd=2 OFFSET 2 LIMIT 50";
        String countQuery = databaseSpecificSQLGenerator.countQueryResult(sql);
        Assertions.assertEquals("SELECT COUNT(*) FROM (SELECT 1 FROM test_table WHERE asd=2) AS temp", countQuery);
    }

    @Test
    public void testInParametersForOnPostgresReleasesConnectionAfterArrayCreation() throws SQLException {
        Mockito.when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.POSTGRESQL);
        final Connection connection = Mockito.mock(Connection.class);
        final Array idArray = Mockito.mock(Array.class);
        Mockito.when(dataSource.getConnection()).thenReturn(connection);
        Mockito.when(connection.createArrayOf(Mockito.eq("bigint"), Mockito.any(Long[].class))).thenReturn(idArray);

        final Object[] parameters = databaseSpecificSQLGenerator.inParametersFor(List.of(1L, 2L, 3L));

        Assertions.assertArrayEquals(new Object[] { idArray }, parameters);
        Mockito.verify(connection).createArrayOf("bigint", new Long[] { 1L, 2L, 3L });
        Mockito.verify(connection).close();
    }

    @Test
    public void testCountQueryResultOnSqlWithLowercaseLimit() {
        String sql = "SELECT 1 FROM test_table WHERE asd=2 limit 25";
        String countQuery = databaseSpecificSQLGenerator.countQueryResult(sql);
        Assertions.assertEquals("SELECT COUNT(*) FROM (SELECT 1 FROM test_table WHERE asd=2) AS temp", countQuery);
    }

    @Test
    public void testCountQueryResultOnSqlWithLowercaseLimitAndOffset() {
        String sql = "SELECT 1 FROM test_table WHERE asd=2 limit 25 offset 180";
        String countQuery = databaseSpecificSQLGenerator.countQueryResult(sql);
        Assertions.assertEquals("SELECT COUNT(*) FROM (SELECT 1 FROM test_table WHERE asd=2) AS temp", countQuery);
    }

    @Test
    public void testCastCharOnPostgresDoesNotTruncateToOneCharacter() {
        Mockito.when(databaseTypeResolver.isPostgreSQL()).thenReturn(true);

        // ::CHAR would be CHAR(1) on PostgreSQL, so code value id 12 would compare as '1'
        Assertions.assertEquals("code.id::VARCHAR", databaseSpecificSQLGenerator.castChar("code.id"));
    }

    @Test
    public void testCastCharOnMySql() {
        Mockito.when(databaseTypeResolver.isMySQL()).thenReturn(true);

        Assertions.assertEquals("CAST(code.id AS CHAR) COLLATE utf8mb4_unicode_ci", databaseSpecificSQLGenerator.castChar("code.id"));
    }

    @Test
    public void testCastCharOnUnsupportedDatabaseThrows() {
        Assertions.assertThrows(IllegalStateException.class, () -> databaseSpecificSQLGenerator.castChar("code.id"));
    }

    // UTC+14: the tenant's clock is hours away from the server's
    private static final String TENANT_ZONE = "Pacific/Kiritimati";

    @AfterEach
    public void clearTenant() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    public void testCurrentTenantDateTimeOnMySqlUsesTheTenantsClock() {
        Mockito.when(databaseTypeResolver.isMySQL()).thenReturn(true);
        assertTenantDateTime("TIMESTAMP('", "')");
    }

    @Test
    public void testCurrentTenantDateTimeOnPostgresUsesTheTenantsClock() {
        Mockito.when(databaseTypeResolver.isPostgreSQL()).thenReturn(true);
        assertTenantDateTime("TIMESTAMP '", "'");
    }

    /**
     * The date part is the business date, so SQL that asks for today as a date and as a timestamp is answered from one
     * day. See FINERACT-3426.
     */
    @Test
    public void testCurrentBusinessDateTimeTakesItsDateFromTheBusinessDate() {
        Mockito.when(databaseTypeResolver.isPostgreSQL()).thenReturn(true);
        setBusinessDate(LocalDate.of(2020, 2, 29));

        final String sql = databaseSpecificSQLGenerator.currentBusinessDateTime();

        Assertions.assertTrue(sql.startsWith("TIMESTAMP '2020-02-29 ") && sql.endsWith("'"), sql);
    }

    /**
     * The time part is still the tenant's own, so a timestamp comparison within the day keeps working.
     */
    @Test
    public void testCurrentBusinessDateTimeKeepsTheTenantsTimeOfDay() {
        Mockito.when(databaseTypeResolver.isMySQL()).thenReturn(true);
        setBusinessDate(LocalDate.of(2020, 2, 29));
        final LocalDateTime before = LocalDateTime.now(ZoneId.of(TENANT_ZONE)).truncatedTo(ChronoUnit.SECONDS);

        final String sql = databaseSpecificSQLGenerator.currentBusinessDateTime();
        final LocalDateTime after = LocalDateTime.now(ZoneId.of(TENANT_ZONE));

        Assertions.assertTrue(sql.startsWith("TIMESTAMP('") && sql.endsWith("')"), sql);
        final LocalDateTime value = LocalDateTime.parse(sql.substring("TIMESTAMP('".length(), sql.length() - "')".length()),
                DateUtils.DEFAULT_DATETIME_FORMATTER);
        Assertions.assertEquals(LocalDate.of(2020, 2, 29), value.toLocalDate(), sql);
        Assertions.assertFalse(value.toLocalTime().isBefore(before.toLocalTime()) || value.toLocalTime().isAfter(after.toLocalTime()),
                "expected the tenant's time of day (" + TENANT_ZONE + ") between " + before.toLocalTime() + " and " + after.toLocalTime()
                        + ", got " + value.toLocalTime());
    }

    private void setBusinessDate(final LocalDate businessDate) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "default", TENANT_ZONE, null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, businessDate)));
    }

    private void assertTenantDateTime(String prefix, String suffix) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "default", TENANT_ZONE, null));
        final LocalDateTime before = LocalDateTime.now(ZoneId.of(TENANT_ZONE)).truncatedTo(ChronoUnit.SECONDS);
        final String sql = databaseSpecificSQLGenerator.currentTenantDateTime();
        final LocalDateTime after = LocalDateTime.now(ZoneId.of(TENANT_ZONE));

        Assertions.assertTrue(sql.startsWith(prefix) && sql.endsWith(suffix), sql);
        final LocalDateTime value = LocalDateTime.parse(sql.substring(prefix.length(), sql.length() - suffix.length()),
                DateUtils.DEFAULT_DATETIME_FORMATTER);
        Assertions.assertFalse(value.isBefore(before) || value.isAfter(after),
                "expected the tenant's time (" + TENANT_ZONE + ") between " + before + " and " + after + ", got " + value);
    }

    @Test
    public void testEscapeKeepsAQuoteInsideTheName() {
        Mockito.when(databaseTypeResolver.isMySQL()).thenReturn(true);
        Assertions.assertEquals("`a``b\"c`", databaseSpecificSQLGenerator.escape("a`b\"c"));

        Mockito.when(databaseTypeResolver.isMySQL()).thenReturn(false);
        Mockito.when(databaseTypeResolver.isPostgreSQL()).thenReturn(true);
        Assertions.assertEquals("\"a`b\"\"c\"", databaseSpecificSQLGenerator.escape("a`b\"c"));
    }
}
