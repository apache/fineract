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
package org.apache.fineract.infrastructure.campaigns.email.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailBusinessRulesData;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailCampaignData;
import org.apache.fineract.infrastructure.campaigns.email.data.EmailCampaignTimeLine;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignStatus;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignStatusEnumerations;
import org.apache.fineract.infrastructure.campaigns.email.domain.EmailCampaignType;
import org.apache.fineract.infrastructure.campaigns.email.exception.EmailBusinessRuleNotFound;
import org.apache.fineract.infrastructure.campaigns.email.exception.EmailCampaignNotFound;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.stubbing.Answer;

/**
 * Runs the QueryDSL queries of {@link EmailCampaignReadPlatformServiceImpl} through a real {@link SQLQueryFactory} on
 * top of a mocked JDBC connection, so that the generated SQL and result mapping are all verified.
 */
class EmailCampaignReadPlatformServiceImplTest {

    private static final String EXPECTED_SQL = """
            select sr.id, sr.report_name, sr.report_type, sr.report_subtype, sr.description, sp.parameter_label, sp.parameter_name
            from stretchy_report sr
            left join stretchy_report_parameter srp
            on srp.report_id = sr.id
            left join stretchy_parameter sp
            on sp.id = srp.parameter_id
            where sr.report_type = ?""";

    private static final String EXPECTED_SQL_ONE_TEMPLATE = EXPECTED_SQL + " and sr.id = ?";

    private static final String EXPECTED_CAMPAIGN_SQL = """
            select ec.id, ec.campaign_name, ec.campaign_type, ec.business_rule_id, ec.param_value, ec.email_subject, ec.email_message, \
            ec.email_attachment_file_format, sr.id, ec.stretchy_report_param_map, ec.status_enum, ec.next_trigger_date, \
            ec.last_trigger_date, ec.closedon_date, clu.username, ec.submittedon_date, sbu.username, ec.approvedon_date, acu.username, \
            ec.recurrence, ec.recurrence_start_date
            from scheduled_email_campaign ec
            left join m_appuser sbu
            on sbu.id = ec.submittedon_userid
            left join m_appuser acu
            on acu.id = ec.approvedon_userid
            left join m_appuser clu
            on clu.id = ec.closedon_userid
            left join stretchy_report sr
            on ec.stretchy_report_id = sr.id
            where ec.is_visible = ?""";

    private static final String EXPECTED_SCHEDULE_ACTIVE_CAMPAIGN_SQL = EXPECTED_CAMPAIGN_SQL.replace("where ec.is_visible = ?",
            "where ec.status_enum = ? and ec.campaign_type = ? and ec.is_visible = ?");

    private static final String EXPECTED_SQL_RETRIEVE_ONE = EXPECTED_CAMPAIGN_SQL.replace("where ec.is_visible = ?",
            "where ec.id = ? and ec.is_visible = ?");

    private static final ZoneId TENANT_ZONE = ZoneId.of("Asia/Kolkata");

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
    void retrieveAllGeneratesExpectedSqlAndBindsParameterOnPostgreSQL() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(),
                new Object[] { 1, "Client Campaign", "Email", "ClientSub", "Description 1", "Office", "officeId" });

        Collection<EmailBusinessRulesData> result = service.retrieveAll();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL, executedSql.get(0));
        verify(statement).setString(1, "Email");
    }

    @Test
    void retrieveAllGeneratesExpectedSqlAndBindsParameterOnMySQL() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(),
                new Object[] { 1, "Client Campaign", "Email", "ClientSub", "Description 1", "Office", "officeId" });

        Collection<EmailBusinessRulesData> result = service.retrieveAll();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL, executedSql.get(0));
        verify(statement).setString(1, "Email");
    }

    @Test
    void retrieveAllGroupsMultipleParametersPerReport() throws SQLException {
        Object[] row1 = new Object[] { 1, "Client Campaign", "Email", "ClientSub", "Description 1", "Office", "officeId" };
        Object[] row2 = new Object[] { 1, "Client Campaign", "Email", "ClientSub", "Description 1", "Date", "dateParam" };
        Object[] row3 = new Object[] { 2, "Loan Campaign", "Email", "LoanSub", "Description 2", "LoanId", "loanId" };

        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), row1, row2, row3);

        Collection<EmailBusinessRulesData> result = service.retrieveAll();

        assertNotNull(result);
        assertEquals(2, result.size());

        Iterator<EmailBusinessRulesData> iterator = result.iterator();
        assertTrue(iterator.hasNext());
        EmailBusinessRulesData report1 = iterator.next();
        assertEquals(1L, report1.getReportId());
        assertEquals("Client Campaign", report1.getReportName());
        assertEquals("Email", report1.getReportType());
        assertEquals("ClientSub", report1.getReportSubType());
        assertEquals("Description 1", report1.getReportDescription());
        assertNotNull(report1.getReportParamName());
        assertEquals(2, report1.getReportParamName().size());
        assertEquals("officeId", report1.getReportParamName().get("Office"));
        assertEquals("dateParam", report1.getReportParamName().get("Date"));

        assertTrue(iterator.hasNext());
        EmailBusinessRulesData report2 = iterator.next();
        assertEquals(2L, report2.getReportId());
        assertEquals("Loan Campaign", report2.getReportName());
        assertEquals("Email", report2.getReportType());
        assertEquals("LoanSub", report2.getReportSubType());
        assertEquals("Description 2", report2.getReportDescription());
        assertNotNull(report2.getReportParamName());
        assertEquals(1, report2.getReportParamName().size());
        assertEquals("loanId", report2.getReportParamName().get("LoanId"));

        assertEquals(EXPECTED_SQL, executedSql.get(0));
        verify(statement).setString(1, "Email");
    }

    @Test
    void retrieveAllMapsReportWithoutParameters() throws SQLException {
        Object[] row = new Object[] { 3, "No Params Campaign", "Email", "NoSub", "No description", null, null };
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), row);

        Collection<EmailBusinessRulesData> result = service.retrieveAll();

        assertNotNull(result);
        assertEquals(1, result.size());
        EmailBusinessRulesData data = result.iterator().next();
        assertEquals(3L, data.getReportId());
        assertEquals("No Params Campaign", data.getReportName());
        assertEquals("Email", data.getReportType());
        assertEquals("NoSub", data.getReportSubType());
        assertEquals("No description", data.getReportDescription());
        assertNotNull(data.getReportParamName());
        assertTrue(data.getReportParamName().isEmpty());

        assertEquals(EXPECTED_SQL, executedSql.get(0));
        verify(statement).setString(1, "Email");
    }

    @Test
    void retrieveAllReturnsEmptyCollectionWhenNoResults() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        Collection<EmailBusinessRulesData> result = service.retrieveAll();

        assertNotNull(result);
        assertTrue(result.isEmpty());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL, executedSql.get(0));
        verify(statement).setString(1, "Email");
    }

    @Test
    void retrieveOneTemplateGeneratesExpectedSqlAndBindsParametersOnPostgreSQL() throws SQLException {
        Object[] row1 = new Object[] { 1, "Client Campaign", "Email", "ClientSub", "Description 1", "Office", "officeId" };
        Object[] row2 = new Object[] { 1, "Client Campaign", "Email", "ClientSub", "Description 1", "Date", "dateParam" };
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), row1, row2);

        EmailBusinessRulesData data = service.retrieveOneTemplate(1L);

        assertNotNull(data);
        assertEquals(1L, data.getReportId());
        assertEquals("Client Campaign", data.getReportName());
        assertEquals("Email", data.getReportType());
        assertEquals("ClientSub", data.getReportSubType());
        assertEquals("Description 1", data.getReportDescription());
        assertEquals(2, data.getReportParamName().size());
        assertEquals("officeId", data.getReportParamName().get("Office"));
        assertEquals("dateParam", data.getReportParamName().get("Date"));

        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL_ONE_TEMPLATE, executedSql.get(0));
        verify(statement).setString(1, "Email");
        verify(statement).setInt(2, 1);
    }

    @Test
    void retrieveOneTemplateGeneratesExpectedSqlAndBindsParametersOnMySQL() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(),
                new Object[] { 1, "Client Campaign", "Email", "ClientSub", "Description 1", "Office", "officeId" });

        EmailBusinessRulesData data = service.retrieveOneTemplate(1L);

        assertNotNull(data);
        assertEquals(1L, data.getReportId());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL_ONE_TEMPLATE, executedSql.get(0));
        verify(statement).setString(1, "Email");
        verify(statement).setInt(2, 1);
    }

    @Test
    void retrieveOneTemplateThrowsWhenBusinessRuleDoesNotExist() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertThrows(EmailBusinessRuleNotFound.class, () -> service.retrieveOneTemplate(99L));

        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL_ONE_TEMPLATE, executedSql.get(0));
        verify(statement).setString(1, "Email");
        verify(statement).setInt(2, 99);
    }

    @Test
    void retrieveAllCampaignGeneratesExpectedSqlAndBindsParameterOnPostgreSQL() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), campaignRow());

        Collection<EmailCampaignData> result = service.retrieveAllCampaign();

        assertEquals(1, result.size());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_CAMPAIGN_SQL, executedSql.get(0));
        verify(statement).setBoolean(1, true);
    }

    @Test
    void retrieveAllCampaignGeneratesExpectedSqlAndBindsParameterOnMySQL() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(), campaignRow());

        Collection<EmailCampaignData> result = service.retrieveAllCampaign();

        assertEquals(1, result.size());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_CAMPAIGN_SQL, executedSql.get(0));
        verify(statement).setBoolean(1, true);
    }

    @Test
    void retrieveAllCampaignMapsAllColumns() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), campaignRow());

        EmailCampaignData data = service.retrieveAllCampaign().iterator().next();

        assertEquals(5L, data.getId());
        assertEquals("Welcome", data.getCampaignName());
        assertEquals(EmailCampaignType.SCHEDULE.getValue(), data.getCampaignType());
        assertEquals(7L, data.getBusinessRuleId());
        assertEquals("{\"officeId\":\"1\"}", data.getParamValue());
        assertEquals((long) EmailCampaignStatus.ACTIVE.getValue(), data.getCampaignStatus().getId());
        assertEquals("Hello", data.getEmailSubject());
        assertEquals("Dear client", data.getEmailMessage());
        assertEquals("PDF", data.getEmailAttachmentFileFormat());
        assertEquals(9L, data.getStretchyReportId());
        assertEquals("{}", data.getStretchyReportParamMap());
        assertEquals(ZonedDateTime.of(2099, 1, 11, 10, 30, 0, 0, TENANT_ZONE), data.getNextTriggerDate());
        assertEquals(LocalDate.of(2099, 1, 10), data.getLastTriggerDate());
        assertEquals(ZonedDateTime.of(2099, 1, 10, 10, 30, 0, 0, TENANT_ZONE), data.getRecurrenceStartDate());
        assertEquals("FREQ=DAILY", data.getRecurrence());

        EmailCampaignTimeLine timeLine = data.getEmailCampaignTimeLine();
        assertEquals(LocalDate.of(2099, 1, 1), timeLine.getSubmittedOnDate());
        assertEquals("submitter", timeLine.getSubmittedByUsername());
        assertEquals(LocalDate.of(2099, 1, 2), timeLine.getActivatedOnDate());
        assertEquals("activator", timeLine.getActivatedByUsername());
        assertEquals(LocalDate.of(2099, 1, 3), timeLine.getClosedOnDate());
        assertEquals("closer", timeLine.getClosedByUsername());
    }

    @Test
    void retrieveAllCampaignMapsCampaignWithoutReportUsersAndDates() throws SQLException {
        Object[] row = new Object[] { 6L, "Draft", EmailCampaignType.DIRECT.getValue(), null, null, "Subject", "Message", null, null, null,
                EmailCampaignStatus.PENDING.getValue(), null, null, null, null, null, null, null, null, null, null };
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), row);

        EmailCampaignData data = service.retrieveAllCampaign().iterator().next();

        assertEquals(6L, data.getId());
        assertNull(data.getBusinessRuleId());
        assertNull(data.getStretchyReportId());
        assertNull(data.getNextTriggerDate());
        assertNull(data.getLastTriggerDate());
        assertNull(data.getRecurrenceStartDate());
        EmailCampaignTimeLine timeLine = data.getEmailCampaignTimeLine();
        assertNull(timeLine.getSubmittedOnDate());
        assertNull(timeLine.getSubmittedByUsername());
        assertNull(timeLine.getActivatedByUsername());
        assertNull(timeLine.getClosedByUsername());
    }

    @Test
    void retrieveAllCampaignReturnsEmptyCollectionWhenNoResults() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertTrue(service.retrieveAllCampaign().isEmpty());
        assertEquals(EXPECTED_CAMPAIGN_SQL, executedSql.get(0));
    }

    @Test
    void retrieveAllScheduleActiveCampaignGeneratesExpectedSqlAndBindsParametersOnPostgreSQL() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build(), campaignRow());

        Collection<EmailCampaignData> result = service.retrieveAllScheduleActiveCampaign();

        assertEquals(1, result.size());
        assertEquals("Welcome", result.iterator().next().getCampaignName());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SCHEDULE_ACTIVE_CAMPAIGN_SQL, executedSql.get(0));
        verifyScheduleActiveParameters();
    }

    @Test
    void retrieveAllScheduleActiveCampaignGeneratesExpectedSqlAndBindsParametersOnMySQL() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(MySQLTemplates.builder().build(), campaignRow());

        Collection<EmailCampaignData> result = service.retrieveAllScheduleActiveCampaign();

        assertEquals(1, result.size());
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SCHEDULE_ACTIVE_CAMPAIGN_SQL, executedSql.get(0));
        verifyScheduleActiveParameters();
    }

    @Test
    void retrieveAllScheduleActiveCampaignReturnsEmptyCollectionWhenNoResults() throws SQLException {
        EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertTrue(service.retrieveAllScheduleActiveCampaign().isEmpty());
        assertEquals(EXPECTED_SCHEDULE_ACTIVE_CAMPAIGN_SQL, executedSql.get(0));
    }

    private void verifyScheduleActiveParameters() throws SQLException {
        verify(statement).setInt(1, EmailCampaignStatus.ACTIVE.getValue());
        verify(statement).setInt(2, EmailCampaignType.SCHEDULE.getValue());
        verify(statement).setBoolean(3, true);
    }

    @Test
    void retrieveOneMapsAllFieldsOnPostgreSQL() throws SQLException {
        EmailCampaignReadPlatformService service = service(PostgreSQLTemplates.builder().build(), fullCampaignRow());

        assertEquals(expectedFullCampaign(), service.retrieveOne(31L));
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL_RETRIEVE_ONE, executedSql.get(0));
        verify(statement).setLong(1, 31L);
        verify(statement).setBoolean(2, true);
    }

    @Test
    void retrieveOneMapsAllFieldsOnMySQL() throws SQLException {
        EmailCampaignReadPlatformService service = service(MySQLTemplates.builder().build(), fullCampaignRow());

        assertEquals(expectedFullCampaign(), service.retrieveOne(31L));
        assertEquals(1, executedSql.size());
        assertEquals(EXPECTED_SQL_RETRIEVE_ONE, executedSql.get(0));
        verify(statement).setLong(1, 31L);
        verify(statement).setBoolean(2, true);
    }

    @Test
    void retrieveOneKeepsNullableColumnsNull() throws SQLException {
        EmailCampaignReadPlatformService service = service(PostgreSQLTemplates.builder().build(),
                new Object[] { 32L, "draft", 1, null, null, "Subject", "Body", null, null, null, EmailCampaignStatus.PENDING.getValue(),
                        null, null, null, null, null, null, null, null, null, null });

        EmailCampaignData campaign = service.retrieveOne(32L);

        assertEquals(32L, campaign.getId());
        assertNull(campaign.getBusinessRuleId());
        assertNull(campaign.getStretchyReportId());
        assertNull(campaign.getNextTriggerDate());
        assertNull(campaign.getLastTriggerDate());
        assertNull(campaign.getRecurrenceStartDate());
        assertEquals(new EmailCampaignTimeLine(), campaign.getEmailCampaignTimeLine());
        assertEquals(EXPECTED_SQL_RETRIEVE_ONE, executedSql.get(0));
    }

    @Test
    void retrieveOneThrowsNotFoundWhenCampaignDoesNotExistOrIsHidden() throws SQLException {
        EmailCampaignReadPlatformService service = service(PostgreSQLTemplates.builder().build());

        EmailCampaignNotFound exception = assertThrows(EmailCampaignNotFound.class, () -> service.retrieveOne(404L));

        assertEquals("error.msg.email.campaign.identifier.not.found", exception.getGlobalisationMessageCode());
        assertEquals("EMAIL_CAMPAIGN with identifier `404` does not exist", exception.getDefaultUserMessage());
        verify(statement).setLong(1, 404L);
        assertEquals(EXPECTED_SQL_RETRIEVE_ONE, executedSql.get(0));
    }

    @Test
    void retrieveOneTemplateRejectsOutOfIntRangeWithoutQuerying() throws SQLException {
        final EmailCampaignReadPlatformServiceImpl service = service(PostgreSQLTemplates.builder().build());

        assertThrows(EmailBusinessRuleNotFound.class, () -> service.retrieveOneTemplate(4294967297L));
        assertTrue(executedSql.isEmpty());
    }

    /**
     * A retrieveOne row, in the column order of the shared campaign query.
     */
    private static Object[] fullCampaignRow() {
        return new Object[] { 31L, "Statements", 2, 5, "{}", "Your statement", "Hello", "PDF", 7, "{\"officeId\":1}",
                EmailCampaignStatus.ACTIVE.getValue(), Timestamp.valueOf(LocalDateTime.of(2026, 12, 1, 7, 30)),
                Timestamp.valueOf(LocalDateTime.of(2026, 11, 22, 7, 30)), null, null, Date.valueOf(LocalDate.of(2026, 10, 29)), "submitter",
                Date.valueOf(LocalDate.of(2026, 10, 30)), "manager", "FREQ=MONTHLY",
                Timestamp.valueOf(LocalDateTime.of(2026, 11, 1, 7, 30)) };
    }

    private static EmailCampaignData expectedFullCampaign() {
        EmailCampaignTimeLine timeLine = new EmailCampaignTimeLine().setSubmittedOnDate(LocalDate.of(2026, 10, 29))
                .setSubmittedByUsername("submitter").setActivatedOnDate(LocalDate.of(2026, 10, 30)).setActivatedByUsername("manager");
        return EmailCampaignData.instance(31L, "Statements", 2, 5L, "{}",
                EmailCampaignStatusEnumerations.status(EmailCampaignStatus.ACTIVE.getValue()), "Your statement", "Hello", "PDF", 7L,
                "{\"officeId\":1}", ZonedDateTime.of(LocalDateTime.of(2026, 12, 1, 7, 30), TENANT_ZONE), LocalDate.of(2026, 11, 22),
                timeLine, ZonedDateTime.of(LocalDateTime.of(2026, 11, 1, 7, 30), TENANT_ZONE), "FREQ=MONTHLY");
    }

    /**
     * A campaign row in the column order of the campaign query.
     */
    private static Object[] campaignRow() {
        return new Object[] { 5L, "Welcome", EmailCampaignType.SCHEDULE.getValue(), 7, "{\"officeId\":\"1\"}", "Hello", "Dear client",
                "PDF", 9, "{}", EmailCampaignStatus.ACTIVE.getValue(), Timestamp.valueOf("2099-01-11 10:30:00"),
                Timestamp.valueOf("2099-01-10 10:30:00"), Date.valueOf("2099-01-03"), "closer", Date.valueOf("2099-01-01"), "submitter",
                Date.valueOf("2099-01-02"), "activator", "FREQ=DAILY", Timestamp.valueOf("2099-01-10 10:30:00") };
    }

    private EmailCampaignReadPlatformServiceImpl service(SQLTemplates templates, Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql.add(invocation.getArgument(0));
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows));

        return new EmailCampaignReadPlatformServiceImpl(new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

    /**
     * A {@link ResultSet} that serves the given rows by column index, including {@link ResultSet#wasNull()}.
     */
    private static ResultSet resultSet(Object[]... rows) {
        AtomicInteger current = new AtomicInteger(-1);
        AtomicInteger lastColumn = new AtomicInteger();

        Answer<Object> answer = invocation -> {
            String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[current.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                Object value = rows[current.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        };

        return mock(ResultSet.class, answer);
    }
}
