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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.aop.support.AopUtils.isAopProxy;
import static org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive;

import com.querydsl.sql.SQLQueryFactory;
import jakarta.ws.rs.core.StreamingOutput;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.apache.fineract.infrastructure.dataqueries.exception.ReportNotFoundException;
import org.apache.fineract.infrastructure.report.service.ReportParameterTypeResolver;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.query.QStretchyReport;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ ReportSqlLookupService.class, ReportSqlLookupServiceDatabaseTest.TestConfig.class })
class ReportSqlLookupServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final String REPORT_NAME = "querydsl_transaction_regression_report";
    private static final String REPORT_SQL = "select 1";
    private static final String PARAMETER_NAME = "querydsl_transaction_regression_parameter";
    private static final String PARAMETER_SQL = "select 2";

    private final JdbcTemplate jdbcTemplate;
    private final ReportSqlLookupService reportSqlLookupService;
    private final SQLQueryFactory sqlQueryFactory;
    private final ReadReportingService readReportingService;

    ReportSqlLookupServiceDatabaseTest(final JdbcTemplate jdbcTemplate, final ReportSqlLookupService reportSqlLookupService,
            final SQLQueryFactory sqlQueryFactory, final ReadReportingService readReportingService) {
        this.jdbcTemplate = jdbcTemplate;
        this.reportSqlLookupService = reportSqlLookupService;
        this.sqlQueryFactory = sqlQueryFactory;
        this.readReportingService = readReportingService;
    }

    @BeforeEach
    void insertReport() {
        jdbcTemplate.update(
                "insert into stretchy_report (report_name, report_type, report_sql, self_service_user_report) values (?, ?, ?, ?)",
                REPORT_NAME, "Table", REPORT_SQL, false);
        final String identifierQuote = jdbcTemplate
                .execute((ConnectionCallback<String>) connection -> connection.getMetaData().getIdentifierQuoteString().trim());
        jdbcTemplate.update(
                "insert into stretchy_parameter (parameter_name, parameter_label, " + identifierQuote + "parameter_displayType"
                        + identifierQuote + ", " + identifierQuote + "parameter_FormatType" + identifierQuote
                        + ", parameter_default, parameter_sql) values (?, ?, ?, ?, ?, ?)",
                PARAMETER_NAME, "Regression parameter", "select", "string", "", PARAMETER_SQL);
    }

    @AfterEach
    void deleteReport() {
        jdbcTemplate.update("delete from stretchy_report where report_name = ?", REPORT_NAME);
        jdbcTemplate.update("delete from stretchy_parameter where parameter_name = ?", PARAMETER_NAME);
    }

    @Test
    void lookupRunsThroughTransactionProxyWithoutCallerTransaction() {
        assertFalse(isActualTransactionActive());
        assertTrue(isAopProxy(reportSqlLookupService));
        assertEquals(REPORT_SQL, reportSqlLookupService.getSql(REPORT_NAME, "report"));
        assertFalse(isActualTransactionActive());
    }

    @Test
    void directQueryFactoryCallWithoutTransactionReproducesOriginalFailure() {
        assertFalse(isActualTransactionActive());
        assertThrows(IllegalStateException.class,
                () -> sqlQueryFactory.select(QStretchyReport.stretchyReport.reportSql).from(QStretchyReport.stretchyReport).fetchFirst());
    }

    @Test
    void missingReportKeepsExistingException() {
        assertThrows(ReportNotFoundException.class, () -> reportSqlLookupService.getSql("no_such_report", "report"));
        assertThrows(ReportNotFoundException.class, () -> reportSqlLookupService.getSql("no_such_parameter", "parameter"));
    }

    @Test
    void nullAndEmptySqlKeepExistingLookupBehavior() {
        jdbcTemplate.update("update stretchy_report set report_sql = null where report_name = ?", REPORT_NAME);
        assertThrows(ReportNotFoundException.class, () -> reportSqlLookupService.getSql(REPORT_NAME, "report"));

        jdbcTemplate.update("update stretchy_report set report_sql = '' where report_name = ?", REPORT_NAME);
        assertEquals("", reportSqlLookupService.getSql(REPORT_NAME, "report"));
    }

    @Test
    void invalidLookupArgumentsAreRejectedBeforeQuerying() {
        assertThrows(IllegalArgumentException.class, () -> reportSqlLookupService.getSql(null, "report"));
        assertThrows(IllegalArgumentException.class, () -> reportSqlLookupService.getSql(REPORT_NAME, null));
        assertThrows(IllegalArgumentException.class,
                () -> reportSqlLookupService.getSql(REPORT_NAME, "report; drop table stretchy_report"));
    }

    @Test
    void getSqlBindsMaliciousReportNameAsParameter() {
        final String maliciousName = "' OR '1'='1";
        assertThrows(ReportNotFoundException.class, () -> reportSqlLookupService.getSql(maliciousName, "report"));
        assertEquals(REPORT_SQL, reportSqlLookupService.getSql(REPORT_NAME, "report"));
    }

    @Test
    void looksUpParameterSqlWithoutCallerTransaction() {
        assertFalse(isActualTransactionActive());
        assertEquals(PARAMETER_SQL, reportSqlLookupService.getSql(PARAMETER_NAME, "parameter"));
        assertFalse(isActualTransactionActive());
    }

    @Test
    void deferredCsvCallbackLooksUpSqlAfterRequestTransactionHasEnded() throws Exception {
        assertFalse(isActualTransactionActive());
        final StreamingOutput streamingOutput = readReportingService.retrieveReportCSV(REPORT_NAME, "report", Map.of());
        assertFalse(isActualTransactionActive());

        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        streamingOutput.write(output);

        assertFalse(isActualTransactionActive());
        assertEquals("\r\n", output.toString(StandardCharsets.UTF_8));
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        ReadReportingService readReportingService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory sqlQueryFactory,
                final ReportSqlLookupService reportSqlLookupService) {
            final GenericDataService genericDataService = mock(GenericDataService.class);
            when(genericDataService.replace(anyString(), anyString(), anyString())).thenAnswer(invocation -> invocation.getArgument(0));
            when(genericDataService.fillGenericResultSet(anyString(), any(Object[].class)))
                    .thenReturn(new GenericResultsetData(List.of(), List.of()));

            final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
            final AppUser appUser = mock(AppUser.class);
            final Office office = mock(Office.class);
            when(context.authenticatedUser()).thenReturn(appUser);
            when(appUser.getOffice()).thenReturn(office);
            when(appUser.getId()).thenReturn(1L);
            when(office.getHierarchy()).thenReturn(".1.");

            final DatabaseSpecificSQLGenerator sqlGenerator = mock(DatabaseSpecificSQLGenerator.class);
            when(sqlGenerator.currentBusinessDate()).thenReturn("2026-12-24");
            when(sqlGenerator.currentBusinessDateTime()).thenReturn("2026-12-24 00:00:00");

            final ReportParameterTypeResolver reportParameterTypeResolver = mock(ReportParameterTypeResolver.class);
            when(reportParameterTypeResolver.loadParamFormatTypes(anyString())).thenReturn(Map.of());
            return new ReadReportingServiceImpl(jdbcTemplate, context, genericDataService, sqlGenerator, mock(FineractProperties.class),
                    reportParameterTypeResolver, reportSqlLookupService, sqlQueryFactory);
        }
    }
}
