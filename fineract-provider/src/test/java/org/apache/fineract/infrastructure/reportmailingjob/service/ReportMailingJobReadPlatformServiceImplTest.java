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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.dataqueries.data.ReportData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobData;
import org.apache.fineract.infrastructure.reportmailingjob.data.ReportMailingJobEmailAttachmentFileFormat;
import org.apache.fineract.infrastructure.reportmailingjob.exception.ReportMailingJobNotFoundException;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies {@link ReportMailingJobReadPlatformServiceImpl#retrieveReportMailingJob(Long)} query structure, joins,
 * predicates, exception handling, and full field mapping through a real QueryDSL {@link SQLQueryFactory}.
 */
@ExtendWith(MockitoExtension.class)
class ReportMailingJobReadPlatformServiceImplTest {

    private static final String TENANT_ZONE = "UTC";
    private static final LocalDateTime START_DT = LocalDateTime.of(2026, 12, 1, 9, 30);
    private static final LocalDateTime PREV_RUN_DT = LocalDateTime.of(2026, 12, 2, 9, 30);
    private static final LocalDateTime NEXT_RUN_DT = LocalDateTime.of(2026, 12, 3, 9, 30);
    private static final LocalDate CREATED_DATE = LocalDate.of(2026, 11, 20);
    private static final LocalDate UPDATED_DATE = LocalDate.of(2026, 11, 25);

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private ColumnValidator columnValidator;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private PaginationHelper paginationHelper;
    @Mock
    private Connection connection;
    @Mock
    private PreparedStatement statement;

    private final List<String> executedSql = new ArrayList<>();

    @BeforeEach
    void setUpTenant() {
        FineractPlatformTenant tenant = new FineractPlatformTenant(1L, "default", "Default", TENANT_ZONE, null);
        ThreadLocalContextUtil.setTenant(tenant);
    }

    @AfterEach
    void clearTenant() {
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @MethodSource("templates")
    void mapsAllFieldsForExistingReportMailingJob(SQLTemplates templates) throws SQLException {
        Object[] row = new Object[] { 42L, "Daily Portfolio", "Daily portfolio summary email", Timestamp.valueOf(START_DT),
                "FREQ=DAILY;INTERVAL=1", Date.valueOf(CREATED_DATE), "mifos", "App", "Administrator", Date.valueOf(UPDATED_DATE), "editor",
                "Jane", "Doe", "ops@example.org", "Daily Report", "Please find attached.",
                ReportMailingJobEmailAttachmentFileFormat.PDF.getValue(), "{\"officeId\":1}", Timestamp.valueOf(PREV_RUN_DT),
                Timestamp.valueOf(NEXT_RUN_DT), "success", "no errors", null, 7, true, 9L, 12, "Client Listing", "Table", "NonPerson",
                "Client", "select * from m_client", "Lists clients", true, false };

        ReportMailingJobReadPlatformServiceImpl service = service(templates, row);

        ReportMailingJobData data = service.retrieveReportMailingJob(42L);

        assertThat(data.getId()).isEqualTo(42L);
        assertThat(data.getName()).isEqualTo("Daily Portfolio");
        assertThat(data.getDescription()).isEqualTo("Daily portfolio summary email");
        assertThat(data.getStartDateTime()).isEqualTo(ZonedDateTime.of(START_DT, ZoneId.of(TENANT_ZONE)));
        assertThat(data.getRecurrence()).isEqualTo("FREQ=DAILY;INTERVAL=1");
        assertThat(data.getEmailRecipients()).isEqualTo("ops@example.org");
        assertThat(data.getEmailSubject()).isEqualTo("Daily Report");
        assertThat(data.getEmailMessage()).isEqualTo("Please find attached.");
        assertThat(data.getEmailAttachmentFileFormat()).isNotNull();
        assertThat(data.getEmailAttachmentFileFormat().getValue()).isEqualTo(ReportMailingJobEmailAttachmentFileFormat.PDF.getValue());
        assertThat(data.getStretchyReportParamMap()).isEqualTo("{\"officeId\":1}");
        assertThat(data.getPreviousRunDateTime()).isEqualTo(ZonedDateTime.of(PREV_RUN_DT, ZoneId.of(TENANT_ZONE)));
        assertThat(data.getNextRunDateTime()).isEqualTo(ZonedDateTime.of(NEXT_RUN_DT, ZoneId.of(TENANT_ZONE)));
        assertThat(data.getPreviousRunStatus()).isEqualTo("success");
        assertThat(data.getPreviousRunErrorLog()).isEqualTo("no errors");
        assertThat(data.getPreviousRunErrorMessage()).isNull();
        assertThat(data.getNumberOfRuns()).isEqualTo(7);
        assertThat(data.isActive()).isTrue();
        assertThat(data.getRunAsUserId()).isEqualTo(9L);

        assertThat(data.getTimeline()).isNotNull();
        assertThat(data.getTimeline().getCreatedOnDate()).isEqualTo(CREATED_DATE);
        assertThat(data.getTimeline().getCreatedByUsername()).isEqualTo("mifos");
        assertThat(data.getTimeline().getCreatedByFirstname()).isEqualTo("App");
        assertThat(data.getTimeline().getCreatedByLastname()).isEqualTo("Administrator");
        assertThat(data.getTimeline().getUpdatedOnDate()).isEqualTo(UPDATED_DATE);
        assertThat(data.getTimeline().getUpdatedByUsername()).isEqualTo("editor");
        assertThat(data.getTimeline().getUpdatedByFirstname()).isEqualTo("Jane");
        assertThat(data.getTimeline().getUpdatedByLastname()).isEqualTo("Doe");

        ReportData report = data.getStretchyReport();
        assertThat(report).isNotNull();
        assertThat(report.getId()).isEqualTo(12L);
        assertThat(report.getReportName()).isEqualTo("Client Listing");
        assertThat(report.getReportType()).isEqualTo("Table");
        assertThat(report.getReportSubType()).isEqualTo("NonPerson");
        assertThat(report.getReportCategory()).isEqualTo("Client");
        assertThat(report.getReportSql()).isEqualTo("select * from m_client");
        assertThat(report.getDescription()).isEqualTo("Lists clients");
        assertThat(report.getCoreReport()).isTrue();
        assertThat(report.getUseReport()).isFalse();

        assertThat(executedSql).hasSize(1);
        assertThat(executedSql.get(0)).contains("from m_report_mailing_job rmj", "inner join m_appuser cbu", "on cbu.id = rmj.createdby_id",
                "left join m_appuser mbu", "on mbu.id = rmj.lastmodifiedby_id", "left join stretchy_report sr",
                "on rmj.stretchy_report_id = sr.id", "rmj.id = ?", "rmj.is_deleted = ?");
        verify(statement).setLong(1, 42L);
        verify(statement).setBoolean(2, false);
    }

    @Test
    void handlesNullableUpdatedByAndNullableStretchyReportAndNullableFields() throws SQLException {
        Object[] row = new Object[] { 99L, "Minimal Job", null, null, null, Date.valueOf(CREATED_DATE), "mifos", "App", "Admin", null, null,
                null, null, "user@example.org", "Subject", "Body", null, null, null, null, null, null, null, null, false, null, null, null,
                null, null, null, null, null, null, null };

        ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), row);

        ReportMailingJobData data = service.retrieveReportMailingJob(99L);

        assertThat(data.getId()).isEqualTo(99L);
        assertThat(data.getStartDateTime()).isNull();
        assertThat(data.getPreviousRunDateTime()).isNull();
        assertThat(data.getNextRunDateTime()).isNull();
        assertThat(data.getEmailAttachmentFileFormat()).isNull();
        assertThat(data.getNumberOfRuns()).isNull();
        assertThat(data.isActive()).isFalse();
        assertThat(data.getRunAsUserId()).isNull();

        assertThat(data.getTimeline().getCreatedByUsername()).isEqualTo("mifos");
        assertThat(data.getTimeline().getUpdatedOnDate()).isNull();
        assertThat(data.getTimeline().getUpdatedByUsername()).isNull();
        assertThat(data.getTimeline().getUpdatedByFirstname()).isNull();
        assertThat(data.getTimeline().getUpdatedByLastname()).isNull();

        ReportData report = data.getStretchyReport();
        assertThat(report).isNotNull();
        assertThat(report.getId()).isNull();
        assertThat(report.getReportName()).isNull();
        assertThat(report.getCoreReport()).isFalse();
        assertThat(report.getUseReport()).isFalse();
    }

    @Test
    void throwsNotFoundExceptionWhenJobIdIsNullWithoutExecutingQuery() {
        SQLQueryFactory queryFactory = new SQLQueryFactory(new Configuration(PostgreSQLTemplates.builder().build()), () -> connection);
        ReportMailingJobReadPlatformServiceImpl service = new ReportMailingJobReadPlatformServiceImpl(jdbcTemplate, queryFactory,
                columnValidator, sqlGenerator, paginationHelper);

        assertThatThrownBy(() -> service.retrieveReportMailingJob(null)).isInstanceOf(ReportMailingJobNotFoundException.class);
        verifyNoInteractions(connection);
    }

    @Test
    void throwsNotFoundExceptionWhenJobIsMissingOrDeleted() throws SQLException {
        ReportMailingJobReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertThatThrownBy(() -> service.retrieveReportMailingJob(999L)).isInstanceOf(ReportMailingJobNotFoundException.class)
                .hasMessageContaining("999");
        verify(statement).setLong(1, 999L);
        verify(statement).setBoolean(2, false);
    }

    @Test
    void retrieveReportMailingJobIsAnnotatedReadOnlyTransactional() throws NoSuchMethodException {
        Method method = ReportMailingJobReadPlatformServiceImpl.class.getMethod("retrieveReportMailingJob", Long.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        assertThat(transactional).isNotNull();
        assertThat(transactional.readOnly()).isTrue();
    }

    private ReportMailingJobReadPlatformServiceImpl service(SQLTemplates templates, Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenAnswer(invocation -> resultSet(rows));
        SQLQueryFactory queryFactory = new SQLQueryFactory(new Configuration(templates), () -> connection);
        return new ReportMailingJobReadPlatformServiceImpl(jdbcTemplate, queryFactory, columnValidator, sqlGenerator, paginationHelper);
    }

    private static ResultSet resultSet(Object[]... rows) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        AtomicInteger index = new AtomicInteger(-1);
        AtomicBoolean lastWasNull = new AtomicBoolean(false);
        when(rs.next()).thenAnswer(invocation -> {
            lastWasNull.set(false);
            return index.incrementAndGet() < rows.length;
        });
        Answer<Object> valueAtColumn = invocation -> {
            int colIndex = invocation.getArgument(0, Integer.class) - 1;
            Object value = rows[index.get()][colIndex];
            lastWasNull.set(value == null);
            return value;
        };
        Mockito.lenient().when(rs.getObject(Mockito.anyInt())).thenAnswer(valueAtColumn);
        Mockito.lenient().when(rs.getLong(Mockito.anyInt())).thenAnswer(invocation -> {
            Object v = valueAtColumn.answer(invocation);
            return v != null ? ((Number) v).longValue() : 0L;
        });
        Mockito.lenient().when(rs.getInt(Mockito.anyInt())).thenAnswer(invocation -> {
            Object v = valueAtColumn.answer(invocation);
            return v != null ? ((Number) v).intValue() : 0;
        });
        Mockito.lenient().when(rs.getBoolean(Mockito.anyInt())).thenAnswer(invocation -> {
            Object v = valueAtColumn.answer(invocation);
            return v != null && (Boolean) v;
        });
        Mockito.lenient().when(rs.getString(Mockito.anyInt())).thenAnswer(valueAtColumn);
        Mockito.lenient().when(rs.getDate(Mockito.anyInt())).thenAnswer(valueAtColumn);
        Mockito.lenient().when(rs.getTimestamp(Mockito.anyInt())).thenAnswer(valueAtColumn);
        Mockito.lenient().when(rs.wasNull()).thenAnswer(invocation -> lastWasNull.get());
        return rs;
    }

    private static Stream<SQLTemplates> templates() {
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
    }
}
