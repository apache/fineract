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
package org.apache.fineract.portfolio.loanaccount.jobs.updateloanarrearsageing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanSchedulePeriodData;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies original-schedule and loan-summary queries through the public job and COB entry points. */
@ExtendWith(MockitoExtension.class)
class LoanArrearsAgeingUpdateHandlerTest {

    private static final String SUMMARY_SELECT = """
            select ml.id as loanId, ml.principal_repaid_derived as principalAmtPaid,
            ml.principal_writtenoff_derived as principalAmtWrittenoff, ml.interest_repaid_derived as interestAmtPaid,
            ml.interest_waived_derived as interestAmtWaived, ml.fee_charges_repaid_derived as feeAmtPaid,
            ml.fee_charges_waived_derived as feeAmtWaived, ml.penalty_charges_repaid_derived as penaltyAmtPaid,
            ml.penalty_charges_waived_derived as penaltyAmtWaived
            from m_loan ml
            """;

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private LoanArrearsAgingService loanArrearsAgingService;
    @Mock
    private PreparedStatement lookupStatement;
    @Mock
    private Connection connection;
    @Mock
    private PreparedStatement statement;
    @Mock
    private PreparedStatement scheduleStatement;
    @Captor
    private ArgumentCaptor<List<Map<String, Object>>> loanSummaries;

    @Captor
    private ArgumentCaptor<Map<Long, List<LoanSchedulePeriodData>>> schedules;
    private String executedSql;
    private String scheduleSql;
    private String lookupSql;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 11, 28))));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        when(sqlGenerator.currentBusinessDate()).thenReturn("DATE '2026-11-28'");
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("default");
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @MethodSource("templates")
    void bulkUpdateSelectsRequestedLoansInIdOrderAndPreservesEverySummaryValue(SQLTemplates templates) throws SQLException {
        long largeLoanId = 3_000_000_057L;
        givenBulkLoanIds(List.of(largeLoanId, 42L));
        givenSchedule();
        givenRows(new Object[] { 42L, new BigDecimal("1234567890123.123456"), new BigDecimal("20.234567"), new BigDecimal("150.345678"),
                new BigDecimal("10.456789"), new BigDecimal("3.567890"), new BigDecimal("1.678901"), new BigDecimal("2.789012"),
                new BigDecimal("0.890123") }, zeroRow(largeLoanId));

        handler(templates).updateLoanArrearsAgeingDetailsForAllLoans();

        final ArgumentCaptor<String[]> batch = ArgumentCaptor.forClass(String[].class);
        final InOrder order = inOrder(jdbcTemplate, loanArrearsAgingService);
        order.verify(jdbcTemplate).batchUpdate(batch.capture());
        order.verify(loanArrearsAgingService).insertOriginalScheduleArrears(anyMap());
        assertThat(batch.getValue()).hasSize(1);
        assertThat(batch.getValue()[0]).contains("m_loan_repayment_schedule").doesNotContain("?");

        List<Map<String, Object>> summaries = forwardedSummaries();
        assertThat(summaries).hasSize(2);
        assertThat(summaries.getFirst()).isEqualTo(Map.of("loanId", 42L, "principalAmtPaid", new BigDecimal("1234567890123.123456"),
                "principalAmtWrittenoff", new BigDecimal("20.234567"), "interestAmtPaid", new BigDecimal("150.345678"), "interestAmtWaived",
                new BigDecimal("10.456789"), "feeAmtPaid", new BigDecimal("3.567890"), "feeAmtWaived", new BigDecimal("1.678901"),
                "penaltyAmtPaid", new BigDecimal("2.789012"), "penaltyAmtWaived", new BigDecimal("0.890123")));
        assertThat(summaries.get(1)).isEqualTo(zeroSummary(largeLoanId));
        assertSummarySql("where ml.id in (?, ?) order by ml.id asc");
        verify(statement).setLong(1, largeLoanId);
        verify(statement).setLong(2, 42L);
    }

    @Test
    void bulkUpdateSkipsOriginalScheduleInsertWhenCurrentScheduleInsertFails() throws SQLException {
        givenLoanIds(List.of(42L));
        givenSchedule(new Object[] { 42L, 1, Date.valueOf("2026-01-01"), Date.valueOf("2026-02-01"), BigDecimal.TEN, null, null, null });
        givenRows(zeroRow(42L));
        final DataIntegrityViolationException failure = new DataIntegrityViolationException("Current schedule insert failed");
        when(jdbcTemplate.batchUpdate(any(String[].class))).thenThrow(failure);

        final LoanArrearsAgeingUpdateHandler handler = handler(PostgreSQLTemplates.builder().build());
        assertThatThrownBy(handler::updateLoanArrearsAgeingDetailsForAllLoans).isSameAs(failure);
        verify(loanArrearsAgingService, never()).insertOriginalScheduleArrears(anyMap());
    }

    @ParameterizedTest
    @MethodSource("templates")
    void cobUpdateBindsSingleLoanAndPreservesZeroBalances(final SQLTemplates templates) throws SQLException {
        when(jdbcTemplate.batchUpdate(contains("m_loan_repayment_schedule"), anyList())).thenReturn(new int[] { 1 });
        givenLoanIds(List.of(42L));
        givenSchedule();
        givenRows(zeroRow(42L));

        handler(templates).updateLoanArrearsAgeingDetails(List.of(42L));

        verify(lookupStatement).setLong(1, 42L);
        assertThat(lookupSql).containsOnlyOnce("?").contains("id = ?");
        final ArgumentCaptor<String> insertSql = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<List<Object[]>> batch = ArgumentCaptor.captor();
        final InOrder order = inOrder(jdbcTemplate, loanArrearsAgingService);
        order.verify(jdbcTemplate).batchUpdate(insertSql.capture(), batch.capture());
        order.verify(loanArrearsAgingService).insertOriginalScheduleArrears(anyMap());
        assertThat(insertSql.getValue()).containsOnlyOnce("?").contains("id = ?");
        assertThat(batch.getValue()).singleElement().satisfies(arguments -> assertThat(arguments).containsExactly(42L));
        assertThat(forwardedSummaries()).containsExactly(zeroSummary(42L));
        assertSummarySql("where ml.id = ? order by ml.id asc");
        verify(statement).setLong(1, 42L);
    }

    @Test
    void targetedBatchBindsEachLoanIdInInputOrderIncludingDuplicates() {
        when(jdbcTemplate.batchUpdate(contains("m_loan_repayment_schedule"), anyList())).thenReturn(new int[] { 0, 0, 0 });

        final LoanArrearsAgeingUpdateHandler handler = handler(PostgreSQLTemplates.builder().build());
        assertThatThrownBy(() -> handler.updateLoanArrearsAgeingDetails(List.of(43L, 42L, 43L)))
                .isInstanceOf(InvalidDataAccessApiUsageException.class);

        final ArgumentCaptor<List<Object[]>> batch = ArgumentCaptor.captor();
        verify(jdbcTemplate).batchUpdate(contains("m_loan_repayment_schedule"), batch.capture());
        assertThat(batch.getValue()).satisfiesExactly(first -> assertThat(first).containsExactly(43L),
                second -> assertThat(second).containsExactly(42L), third -> assertThat(third).containsExactly(43L));
    }

    @ParameterizedTest
    @MethodSource("templates")
    void bulkUpdateForwardsEmptySummaryWhenSelectedLoansHaveNoSummaryRows(SQLTemplates templates) throws SQLException {
        givenBulkLoanIds(List.of(42L));
        givenSchedule();
        givenRows();

        handler(templates).updateLoanArrearsAgeingDetailsForAllLoans();

        assertThat(forwardedSummaries()).isEmpty();
        assertSummarySql("where ml.id = ? order by ml.id asc");
        verify(statement).setLong(1, 42L);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void bulkUpdateMapsOriginalScheduleAndBuildsLatestVersionAndGraceCutoffQuery(SQLTemplates templates) throws SQLException {
        givenBulkLoanIds(List.of(42L, 43L));
        givenSchedule(
                new Object[] { 42L, 1, Date.valueOf("2026-01-01"), Date.valueOf("2026-02-01"), new BigDecimal("100.123456"), null,
                        new BigDecimal("2.500000"), null },
                new Object[] { 43L, 2, Date.valueOf("2026-02-01"), Date.valueOf("2026-02-02"), null, new BigDecimal("3.250000"), null,
                        new BigDecimal("1.000000") });
        givenRows();

        handler(templates).updateLoanArrearsAgeingDetailsForAllLoans();

        forwardedSummaries();
        Map<Long, List<LoanSchedulePeriodData>> schedule = schedules.getValue();
        assertThat(schedule.keySet()).containsExactlyInAnyOrder(42L, 43L);
        LoanSchedulePeriodData first = schedule.get(42L).getFirst();
        assertThat(first.getPeriod()).isEqualTo(1);
        assertThat(first.getFromDate()).isEqualTo(Date.valueOf("2026-01-01").toLocalDate());
        assertThat(first.getDueDate()).isEqualTo(Date.valueOf("2026-02-01").toLocalDate());
        assertThat(first.getPrincipalDue()).isEqualByComparingTo("100.123456");
        assertThat(first.getInterestDue()).isZero();
        assertThat(first.getFeeChargesDue()).isEqualByComparingTo("2.500000");
        assertThat(first.getPenaltyChargesDue()).isZero();
        LoanSchedulePeriodData second = schedule.get(43L).getFirst();
        assertThat(second.getPeriod()).isEqualTo(2);
        assertThat(second.getFromDate()).isEqualTo(Date.valueOf("2026-02-01").toLocalDate());
        assertThat(second.getPrincipalDue()).isZero();
        assertThat(second.getInterestDue()).isEqualByComparingTo("3.250000");
        assertThat(second.getFeeChargesDue()).isZero();
        assertThat(second.getPenaltyChargesDue()).isEqualByComparingTo("1.000000");

        String sql = scheduleSql.replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        assertThat(sql).contains("inner join m_loan_repayment_schedule_history mr on mr.loan_id = ml.id", "mr.duedate < ",
                "ml.id in (?, ?)", "mr.version = (select max(lrs.version)", "from m_loan_repayment_schedule_history lrs",
                "lrs.loan_id = mr.loan_id", "order by ml.id asc, mr.duedate asc");
        assertThat(sql).contains(templates instanceof PostgreSQLTemplates ? "interval '1 day'" : "date_sub(");
        assertThat(sql).contains("coalesce(ml.grace_on_arrears_ageing, ?)");
        // Parameters are bound in SQL order: the grace default inside the cutoff, then the requested loan ids.
        verify(scheduleStatement).setInt(1, 0);
        verify(scheduleStatement).setLong(2, 42L);
        verify(scheduleStatement).setLong(3, 43L);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void bulkUpdateSkipsSummaryQueryWhenNoLoansUseOriginalSchedule(final SQLTemplates templates) throws SQLException {
        givenBulkLoanIds(List.of());

        handler(templates).updateLoanArrearsAgeingDetailsForAllLoans();

        assertThat(lookupSql).doesNotContain("?");
        verifyNoInteractions(statement, scheduleStatement);
        verify(loanArrearsAgingService).insertOriginalScheduleArrears(Map.of());
    }

    @ParameterizedTest
    @MethodSource("templates")
    void lookupBindsNullAsBigint(final SQLTemplates templates) throws SQLException {
        givenLoanIds(List.of());

        assertThat(handler(templates).findLoanIdsWithOriginalSchedule(Collections.singletonList(null))).isEmpty();

        assertThat(lookupSql).containsOnlyOnce("?").contains("id = ?");
        verify(lookupStatement).setNull(1, Types.BIGINT);
    }

    private void givenLoanIds(final List<Long> loanIds) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            final String sql = invocation.getArgument(0);
            if (sql.contains("m_loan_repayment_schedule_history")) {
                scheduleSql = sql;
                return scheduleStatement;
            }
            if (sql.contains("m_loan_repayment_schedule")) {
                lookupSql = sql;
                return lookupStatement;
            }
            executedSql = sql;
            return statement;
        });
        final Object[][] rows = loanIds.stream().map(id -> new Object[] { id }).toArray(Object[][]::new);
        when(lookupStatement.executeQuery()).thenReturn(resultSet(rows));
    }

    private void givenBulkLoanIds(final List<Long> loanIds) throws SQLException {
        givenLoanIds(loanIds);
        when(jdbcTemplate.batchUpdate(any(String[].class))).thenReturn(new int[0]);
    }

    private void givenSchedule(Object[]... rows) throws SQLException {
        when(scheduleStatement.executeQuery()).thenReturn(resultSet(rows));
    }

    private void givenRows(final Object[]... rows) throws SQLException {
        when(statement.executeQuery()).thenReturn(resultSet(rows));
    }

    private LoanArrearsAgeingUpdateHandler handler(final SQLTemplates templates) {
        when(sqlGenerator.subDate(anyString(), eq("{0}"), eq("day"))).thenReturn(templates instanceof PostgreSQLTemplates
                ? "(DATE '2026-11-28'::TIMESTAMP - {0} * INTERVAL '1 day')" : "DATE_SUB(DATE('2026-11-28'), INTERVAL {0} day)");
        return new LoanArrearsAgeingUpdateHandler(jdbcTemplate, sqlGenerator, loanArrearsAgingService,
                new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

    private List<Map<String, Object>> forwardedSummaries() {
        verify(loanArrearsAgingService).updateScheduleWithPaidDetail(schedules.capture(), loanSummaries.capture());
        return loanSummaries.getValue();
    }

    private void assertSummarySql(String filterAndOrder) {
        assertThat(executedSql.replaceAll("\\s+", " ").trim()).isEqualTo((SUMMARY_SELECT + filterAndOrder).replaceAll("\\s+", " ").trim());
    }

    private static Stream<SQLTemplates> templates() {
        // MariaDB uses the same QueryDSL templates as MySQL.
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
    }

    private static Object[] zeroRow(long loanId) {
        return new Object[] { loanId, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO };
    }

    private static Map<String, Object> zeroSummary(long loanId) {
        return Map.of("loanId", loanId, "principalAmtPaid", BigDecimal.ZERO, "principalAmtWrittenoff", BigDecimal.ZERO, "interestAmtPaid",
                BigDecimal.ZERO, "interestAmtWaived", BigDecimal.ZERO, "feeAmtPaid", BigDecimal.ZERO, "feeAmtWaived", BigDecimal.ZERO,
                "penaltyAmtPaid", BigDecimal.ZERO, "penaltyAmtWaived", BigDecimal.ZERO);
    }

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
