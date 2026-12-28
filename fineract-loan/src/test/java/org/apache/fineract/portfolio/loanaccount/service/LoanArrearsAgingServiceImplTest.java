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
package org.apache.fineract.portfolio.loanaccount.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanSchedulePeriodData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies the original-schedule query and its mapping on the PostgreSQL and MySQL templates. */
@ExtendWith(MockitoExtension.class)
class LoanArrearsAgingServiceImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private BusinessEventNotifierService businessEventNotifierService;
    @Mock
    private DatabaseTypeResolver databaseTypeResolver;
    @Mock
    private Connection connection;
    @Mock
    private PreparedStatement statement;

    private String executedSql;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Asia/Kolkata", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 11, 28))));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
    }

    @AfterEach
    void tearDown() {
        MoneyHelper.clearCacheForTenant("default");
        ThreadLocalContextUtil.reset();
    }

    @ParameterizedTest
    @MethodSource("templates")
    void getScheduleDateMapsLatestScheduleRowsPerLoanAndBindsGraceDefaultAndLoanIds(SQLTemplates templates) throws SQLException {
        givenRows(
                new Object[] { 42L, 1, Date.valueOf("2026-01-01"), Date.valueOf("2026-02-01"), new BigDecimal("100.123456"), null,
                        new BigDecimal("2.500000"), null },
                new Object[] { 42L, 2, Date.valueOf("2026-02-01"), Date.valueOf("2026-03-01"), new BigDecimal("100.000000"),
                        new BigDecimal("4.000000"), null, null },
                new Object[] { 43L, 1, Date.valueOf("2026-02-01"), Date.valueOf("2026-02-02"), null, new BigDecimal("3.250000"), null,
                        new BigDecimal("1.000000") });

        Map<Long, List<LoanSchedulePeriodData>> schedule = service(templates).getScheduleDate("42, 43");

        assertThat(schedule.keySet()).containsExactlyInAnyOrder(42L, 43L);
        assertThat(schedule.get(42L)).extracting(LoanSchedulePeriodData::getPeriod).containsExactly(1, 2);
        LoanSchedulePeriodData first = schedule.get(42L).getFirst();
        assertThat(first.getFromDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(first.getDueDate()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(first.getPrincipalDue()).isEqualByComparingTo("100.123456");
        assertThat(first.getInterestDue()).isZero();
        assertThat(first.getFeeChargesDue()).isEqualByComparingTo("2.500000");
        assertThat(first.getPenaltyChargesDue()).isZero();
        LoanSchedulePeriodData other = schedule.get(43L).getFirst();
        assertThat(other.getPeriod()).isEqualTo(1);
        assertThat(other.getDueDate()).isEqualTo(LocalDate.of(2026, 2, 2));
        assertThat(other.getPrincipalDue()).isZero();
        assertThat(other.getInterestDue()).isEqualByComparingTo("3.250000");
        assertThat(other.getFeeChargesDue()).isZero();
        assertThat(other.getPenaltyChargesDue()).isEqualByComparingTo("1.000000");

        assertScheduleSql(templates, "ml.id in (?, ?)");
        verify(statement).setInt(1, 0);
        verify(statement).setLong(2, 42L);
        verify(statement).setLong(3, 43L);
    }

    @ParameterizedTest
    @MethodSource("templates")
    void originalScheduleUpdateQueriesOnlyThatLoanAndWritesNothingWhenNoInstallmentIsOverdue(SQLTemplates templates) throws SQLException {
        Loan loan = mock(Loan.class);
        when(loan.getId()).thenReturn(42L);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(42L))).thenReturn(1);
        givenRows();

        service(templates).updateLoanArrearsAgeingDetailsWithOriginalSchedule(loan);

        assertScheduleSql(templates, "ml.id = ?");
        verify(statement).setInt(1, 0);
        verify(statement).setLong(2, 42L);
        verify(jdbcTemplate).queryForObject(anyString(), eq(Integer.class), eq(42L));
        verifyNoMoreInteractions(jdbcTemplate);
    }

    private LoanArrearsAgingServiceImpl service(SQLTemplates templates) {
        if (templates instanceof PostgreSQLTemplates) {
            when(databaseTypeResolver.isPostgreSQL()).thenReturn(true);
        } else {
            when(databaseTypeResolver.isMySQL()).thenReturn(true);
        }
        return new LoanArrearsAgingServiceImpl(jdbcTemplate, businessEventNotifierService,
                new DatabaseSpecificSQLGenerator(databaseTypeResolver, null),
                new SQLQueryFactory(new Configuration(templates), () -> connection));
    }

    private void givenRows(Object[]... rows) throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql = invocation.getArgument(0);
            return statement;
        });
        when(statement.executeQuery()).thenReturn(resultSet(rows));
    }

    private void assertScheduleSql(SQLTemplates templates, String loanFilter) {
        String cutoff = templates instanceof PostgreSQLTemplates
                ? "(DATE '2026-11-28'::TIMESTAMP - coalesce(ml.grace_on_arrears_ageing, ?) * INTERVAL '1 day')"
                : "DATE_SUB(DATE('2026-11-28'), INTERVAL coalesce(ml.grace_on_arrears_ageing, ?) day)";
        String expected = "select ml.id, mr.installment, mr.fromdate, mr.duedate, mr.principal_amount, mr.interest_amount, "
                + "mr.fee_charges_amount, mr.penalty_charges_amount from m_loan ml "
                + "inner join m_loan_repayment_schedule_history mr on mr.loan_id = ml.id where mr.duedate < " + cutoff + " and "
                + loanFilter + " and mr.version = (select max(lrs.version) from m_loan_repayment_schedule_history lrs "
                + "where lrs.loan_id = mr.loan_id) order by ml.id asc, mr.duedate asc";
        assertThat(executedSql.replaceAll("\\s+", " ").trim()).isEqualTo(expected);
    }

    private static Stream<SQLTemplates> templates() {
        // MariaDB uses the same QueryDSL templates as MySQL.
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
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
