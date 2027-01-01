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
package org.apache.fineract.infrastructure.reportmailingjob.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.dataqueries.data.ReportData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobTimelineData;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

class ReportMailingJobReadPlatformServiceImplTest {

    private static final ZoneId TENANT_ZONE = ZoneId.of("Asia/Kolkata");

    private static final String SELECT_FROM_JOINS_WHERE = """
            select rmj.id, rmj.name, rmj.description, rmj.start_datetime, rmj.recurrence, rmj.created_date, \
            cbu.username, cbu.firstname, cbu.lastname, rmj.lastmodified_date, mbu.username, mbu.firstname, mbu.lastname, \
            rmj.email_recipients, rmj.email_subject, rmj.email_message, rmj.email_attachment_file_format, \
            rmj.stretchy_report_param_map, rmj.previous_run_datetime, rmj.next_run_datetime, rmj.previous_run_status, \
            rmj.previous_run_error_log, rmj.previous_run_error_message, rmj.number_of_runs, rmj.is_active, rmj.run_as_userid, \
            sr.id, sr.report_name, sr.report_type, sr.report_subtype, sr.report_category, sr.report_sql, sr.description, \
            sr.core_report, sr.use_report
            from m_report_mailing_job rmj
            inner join m_appuser cbu
            on cbu.id = rmj.createdby_id
            left join m_appuser mbu
            on mbu.id = rmj.lastmodifiedby_id
            left join stretchy_report sr
            on rmj.stretchy_report_id = sr.id
            where rmj.is_deleted = ?
            """;

    private static final String COUNT_SQL = """
            select count(*)
            from m_report_mailing_job rmj
            inner join m_appuser cbu
            on cbu.id = rmj.createdby_id
            where rmj.is_deleted = ?
            """;

    private final Connection connection = mock(Connection.class);
    private final PreparedStatement statement = mock(PreparedStatement.class);
    private final List<String> executedSql = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", TENANT_ZONE.getId(), null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void retrieveAllUsesDefaultOrderAndMapsAllFieldsOnPostgreSQL() throws SQLException {
        assertDefaultOrderAndMapping(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveAllUsesDefaultOrderAndMapsAllFieldsOnMySQL() throws SQLException {
        assertDefaultOrderAndMapping(MySQLTemplates.builder().build());
    }

    private void assertDefaultOrderAndMapping(final SQLTemplates templates) throws SQLException {
        final LocalDate createdDate = LocalDate.of(2026, 1, 10);
        final LocalDate updatedDate = LocalDate.of(2026, 2, 15);
        final LocalDateTime startDateTime = LocalDateTime.of(2026, 3, 1, 8, 30);
        final LocalDateTime previousRun = LocalDateTime.of(2026, 3, 2, 9, 0);
        final LocalDateTime nextRun = LocalDateTime.of(2026, 3, 3, 9, 0);

        final ReportMailingJobReadPlatformServiceImpl service = service(templates, 5L,
                jobRow(1L, "Daily Summary", "Morning report", Timestamp.valueOf(startDateTime), "FREQ=DAILY", Date.valueOf(createdDate),
                        "creator", "Alice", "Smith", Date.valueOf(updatedDate), "modifier", "Bob", "Jones", "ops@example.com",
                        "Daily Report", "Please find attached.", "CSV", "{\"R_officeId\":1}", Timestamp.valueOf(previousRun),
                        Timestamp.valueOf(nextRun), "success", null, null, 12, Boolean.TRUE, 7L, 42, "Active Loans", "Table",
                        "NonTriggered", "Loan", "select 1", "Loans report", Boolean.TRUE, Boolean.TRUE));

        final Page<ReportMailingJobData> page = service.retrieveAllReportMailingJobs(SearchParameters.builder().build());

        assertEquals(5, page.getTotalFilteredRecords());
        assertEquals(1, page.getPageItems().size());

        final ReportMailingJobData job = page.getPageItems().get(0);
        assertEquals(1L, job.getId());
        assertEquals("Daily Summary", job.getName());
        assertEquals("Morning report", job.getDescription());
        assertEquals(startDateTime.atZone(TENANT_ZONE), job.getStartDateTime());
        assertEquals("FREQ=DAILY", job.getRecurrence());
        assertEquals("ops@example.com", job.getEmailRecipients());
        assertEquals("Daily Report", job.getEmailSubject());
        assertEquals("Please find attached.", job.getEmailMessage());
        assertNotNull(job.getEmailAttachmentFileFormat());
        assertEquals(ReportMailingJobEmailAttachmentFileFormat.CSV.getId().longValue(), job.getEmailAttachmentFileFormat().getId());
        assertEquals(ReportMailingJobEmailAttachmentFileFormat.CSV.getCode(), job.getEmailAttachmentFileFormat().getCode());
        assertEquals(ReportMailingJobEmailAttachmentFileFormat.CSV.getValue(), job.getEmailAttachmentFileFormat().getValue());
        assertEquals("{\"R_officeId\":1}", job.getStretchyReportParamMap());
        assertEquals(previousRun.atZone(TENANT_ZONE), job.getPreviousRunDateTime());
        assertEquals(nextRun.atZone(TENANT_ZONE), job.getNextRunDateTime());
        assertEquals("success", job.getPreviousRunStatus());
        assertNull(job.getPreviousRunErrorLog());
        assertNull(job.getPreviousRunErrorMessage());
        assertEquals(12, job.getNumberOfRuns());
        assertTrue(job.isActive());
        assertEquals(7L, job.getRunAsUserId());

        final ReportMailingJobTimelineData timeline = job.getTimeline();
        assertNotNull(timeline);
        assertEquals(createdDate, timeline.getCreatedOnDate());
        assertEquals("creator", timeline.getCreatedByUsername());
        assertEquals("Alice", timeline.getCreatedByFirstname());
        assertEquals("Smith", timeline.getCreatedByLastname());
        assertEquals(updatedDate, timeline.getUpdatedOnDate());
        assertEquals("modifier", timeline.getUpdatedByUsername());
        assertEquals("Bob", timeline.getUpdatedByFirstname());
        assertEquals("Jones", timeline.getUpdatedByLastname());

        final ReportData report = job.getStretchyReport();
        assertNotNull(report);
        assertEquals(42L, report.getId());
        assertEquals("Active Loans", report.getReportName());
        assertEquals("Table", report.getReportType());
        assertEquals("NonTriggered", report.getReportSubType());
        assertEquals("Loan", report.getReportCategory());
        assertEquals("select 1", report.getReportSql());
        assertEquals("Loans report", report.getDescription());
        assertTrue(report.getCoreReport());
        assertTrue(report.getUseReport());
        assertNull(report.getReportParameters());

        assertEquals(2, executedSql.size());
        assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " order by rmj.name asc"), normalize(executedSql.get(0)));
        assertEquals(normalize(COUNT_SQL), normalize(executedSql.get(1)));
    }

    @Test
    void retrieveAllAppliesCustomOrderSortAndPaginationOnPostgreSQL() throws SQLException {
        assertCustomOrderSortAndPagination(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveAllAppliesCustomOrderSortAndPaginationOnMySQL() throws SQLException {
        assertCustomOrderSortAndPagination(MySQLTemplates.builder().build());
    }

    private void assertCustomOrderSortAndPagination(final SQLTemplates templates) throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(templates, 25L);
        final SearchParameters searchParameters = SearchParameters.builder().orderBy("startDateTime").sortOrder("DESC").limit(10).offset(20)
                .build();

        final Page<ReportMailingJobData> page = service.retrieveAllReportMailingJobs(searchParameters);

        assertEquals(25, page.getTotalFilteredRecords());
        assertTrue(page.getPageItems().isEmpty());
        assertEquals(2, executedSql.size());
        assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " order by rmj.start_datetime desc limit ? offset ?"),
                normalize(executedSql.get(0)));
        assertEquals(normalize(COUNT_SQL), normalize(executedSql.get(1)));
    }

    @Test
    void retrieveAllDefaultsSortOrderToAscWhenOrderByHasNoSortOrder() throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);
        final SearchParameters searchParameters = SearchParameters.builder().orderBy("reportName").build();

        service.retrieveAllReportMailingJobs(searchParameters);

        assertEquals(2, executedSql.size());
        assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " order by sr.report_name asc"), normalize(executedSql.get(0)));
        assertEquals(normalize(COUNT_SQL), normalize(executedSql.get(1)));
    }

    @Test
    void retrieveAllSupportsRawSnakeCaseOrderByColumns() throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);
        final List<Map.Entry<String, String>> columns = List.of(Map.entry("next_run_datetime", "rmj.next_run_datetime"),
                Map.entry("previous_run_datetime", "rmj.previous_run_datetime"), Map.entry("number_of_runs", "rmj.number_of_runs"),
                Map.entry("email_recipients", "rmj.email_recipients"), Map.entry("email_subject", "rmj.email_subject"),
                Map.entry("email_message", "rmj.email_message"),
                Map.entry("email_attachment_file_format", "rmj.email_attachment_file_format"),
                Map.entry("stretchy_report_param_map", "rmj.stretchy_report_param_map"),
                Map.entry("previous_run_status", "rmj.previous_run_status"),
                Map.entry("previous_run_error_log", "rmj.previous_run_error_log"),
                Map.entry("previous_run_error_message", "rmj.previous_run_error_message"), Map.entry("run_as_userid", "rmj.run_as_userid"),
                Map.entry("report_name", "sr.report_name"), Map.entry("report_type", "sr.report_type"),
                Map.entry("report_subtype", "sr.report_subtype"), Map.entry("report_category", "sr.report_category"),
                Map.entry("report_sql", "sr.report_sql"), Map.entry("core_report", "sr.core_report"),
                Map.entry("use_report", "sr.use_report"));

        for (final Map.Entry<String, String> entry : columns) {
            executedSql.clear();
            when(statement.executeQuery()).thenReturn(resultSet(), resultSet(new Object[] { 0L }));
            final SearchParameters searchParameters = SearchParameters.builder().orderBy(entry.getKey()).sortOrder("DESC").build();

            service.retrieveAllReportMailingJobs(searchParameters);

            assertEquals(2, executedSql.size());
            assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " order by " + entry.getValue() + " desc"), normalize(executedSql.get(0)));
            assertEquals(normalize(COUNT_SQL), normalize(executedSql.get(1)));
        }
    }

    @Test
    void retrieveAllAppliesCommaSeparatedOrderByWithSortOrderOnFinalColumn() throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);

        service.retrieveAllReportMailingJobs(SearchParameters.builder().orderBy("name,id").sortOrder("DESC").build());

        assertEquals(2, executedSql.size());
        assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " order by rmj.name asc, rmj.id desc"), normalize(executedSql.get(0)));
        assertEquals(normalize(COUNT_SQL), normalize(executedSql.get(1)));

        executedSql.clear();
        when(statement.executeQuery()).thenReturn(resultSet(), resultSet(new Object[] { 0L }));
        service.retrieveAllReportMailingJobs(SearchParameters.builder().orderBy("name, id").build());

        assertEquals(2, executedSql.size());
        assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " order by rmj.name asc, rmj.id asc"), normalize(executedSql.get(0)));
        assertEquals(normalize(COUNT_SQL), normalize(executedSql.get(1)));
    }

    @Test
    void retrieveAllOmitsLimitAndOffsetWhenOffsetIsProvidedWithoutLimit() throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);
        final SearchParameters searchParameters = SearchParameters.builder().offset(15).build();

        service.retrieveAllReportMailingJobs(searchParameters);

        assertEquals(2, executedSql.size());
        assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " order by rmj.name asc"), normalize(executedSql.get(0)));
        assertEquals(normalize(COUNT_SQL), normalize(executedSql.get(1)));
    }

    @Test
    void retrieveAllRejectsUnsupportedOrderByWithoutExecutingSql() throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);
        final SearchParameters unsupportedColumn = SearchParameters.builder().orderBy("unsupportedColumn").build();
        final SearchParameters partiallyInvalid = SearchParameters.builder().orderBy("name,invalid_col").build();
        final SearchParameters trailingComma = SearchParameters.builder().orderBy("name,").build();
        final SearchParameters leadingComma = SearchParameters.builder().orderBy(",id").build();
        final SearchParameters blankToken = SearchParameters.builder().orderBy("name, ,id").build();
        final SearchParameters injectionAttempt = SearchParameters.builder().orderBy("name; drop table m_report_mailing_job").build();

        assertThrows(InputValidationException.class, () -> service.retrieveAllReportMailingJobs(unsupportedColumn));
        final InputValidationException partialEx = assertThrows(InputValidationException.class,
                () -> service.retrieveAllReportMailingJobs(partiallyInvalid));
        assertEquals("Input validation error: orderBy column is not supported: invalid_col", partialEx.getMessage());
        assertThrows(InputValidationException.class, () -> service.retrieveAllReportMailingJobs(trailingComma));
        assertThrows(InputValidationException.class, () -> service.retrieveAllReportMailingJobs(leadingComma));
        assertThrows(InputValidationException.class, () -> service.retrieveAllReportMailingJobs(blankToken));
        assertThrows(InputValidationException.class, () -> service.retrieveAllReportMailingJobs(injectionAttempt));
        verifyNoInteractions(connection);
    }

    @Test
    void retrieveAllRejectsUnsupportedSortOrderWithoutExecutingSql() throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 0L);
        final SearchParameters searchParameters = SearchParameters.builder().orderBy("name").sortOrder("SIDEWAYS").build();

        final InputValidationException ex = assertThrows(InputValidationException.class,
                () -> service.retrieveAllReportMailingJobs(searchParameters));
        assertEquals("Input validation error: sortOrder must be ASC or DESC", ex.getMessage());
        verifyNoInteractions(connection);
    }

    @Test
    void retrieveAllMapsNullOptionalColumnsWithoutNpe() throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), 1L,
                jobRow(2L, "Minimal Job", null, null, null, null, "creator", "Alice", "Smith", null, null, null, null, "ops@example.com",
                        "Subject", "Body", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                        null, null, null));

        final Page<ReportMailingJobData> page = service.retrieveAllReportMailingJobs(SearchParameters.builder().build());

        assertEquals(1, page.getTotalFilteredRecords());
        assertEquals(1, page.getPageItems().size());

        final ReportMailingJobData job = page.getPageItems().get(0);
        assertEquals(2L, job.getId());
        assertEquals("Minimal Job", job.getName());
        assertNull(job.getStartDateTime());
        assertNull(job.getEmailAttachmentFileFormat());
        assertNull(job.getPreviousRunDateTime());
        assertNull(job.getNextRunDateTime());
        assertNull(job.getNumberOfRuns());
        assertFalse(job.isActive());
        assertNull(job.getRunAsUserId());

        final ReportMailingJobTimelineData timeline = job.getTimeline();
        assertNotNull(timeline);
        assertNull(timeline.getCreatedOnDate());
        assertEquals("creator", timeline.getCreatedByUsername());
        assertNull(timeline.getUpdatedOnDate());
        assertNull(timeline.getUpdatedByUsername());
        assertNull(timeline.getUpdatedByFirstname());
        assertNull(timeline.getUpdatedByLastname());

        final ReportData report = job.getStretchyReport();
        assertNotNull(report);
        assertNull(report.getId());
        assertNull(report.getReportName());
        assertNull(report.getReportType());
        assertNull(report.getReportSubType());
        assertNull(report.getReportCategory());
        assertNull(report.getReportSql());
        assertNull(report.getDescription());
        assertFalse(report.getCoreReport());
        assertFalse(report.getUseReport());
    }

    @Test
    void retrieveAllActiveFiltersOnActiveAndOrdersByNameOnPostgreSQL() throws SQLException {
        assertRetrieveAllActive(PostgreSQLTemplates.builder().build());
    }

    @Test
    void retrieveAllActiveFiltersOnActiveAndOrdersByNameOnMySQL() throws SQLException {
        assertRetrieveAllActive(MySQLTemplates.builder().build());
    }

    private void assertRetrieveAllActive(final SQLTemplates templates) throws SQLException {
        final ReportMailingJobReadPlatformServiceImpl service = service(templates, 0L);

        assertTrue(service.retrieveAllActiveReportMailingJobs().isEmpty());

        assertEquals(1, executedSql.size());
        assertEquals(normalize(SELECT_FROM_JOINS_WHERE + " and rmj.is_active = ? order by rmj.name asc"), normalize(executedSql.get(0)));
    }

    private static Object[] jobRow(final Object... values) {
        return values;
    }

    private static String normalize(final String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }

    private ReportMailingJobReadPlatformServiceImpl service(final SQLTemplates templates, final long totalCount, final Object[]... rows)
            throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows), resultSet(new Object[] { totalCount }));
        final SQLQueryFactory factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
        return new ReportMailingJobReadPlatformServiceImpl(mock(JdbcTemplate.class), factory);
    }

    private static ResultSet resultSet(final Object[]... rows) {
        final AtomicInteger currentRow = new AtomicInteger(-1);
        final AtomicInteger lastColumn = new AtomicInteger();
        return mock(ResultSet.class, invocation -> {
            final String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return currentRow.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[currentRow.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                final Object value = rows[currentRow.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        });
    }
}
