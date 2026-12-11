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

import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanArrearsAging.mLoanArrearsAging;
import static org.apache.fineract.query.QMLoanRepaymentScheduleHistory.mLoanRepaymentScheduleHistory;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.domain.Loan;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepaymentScheduleInstallment;
import org.apache.fineract.portfolio.loanaccount.domain.LoanSummary;
import org.apache.fineract.portfolio.loanaccount.loanschedule.data.LoanSchedulePeriodData;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ LoanArrearsAgingServiceImpl.class, LoanArrearsAgingUpdateDatabaseTest.GeneratorConfiguration.class })
class LoanArrearsAgingUpdateDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2025, 6, 15);
    private static final Timestamp AUDIT_TIME = Timestamp.valueOf("2025-06-15 12:00:00");
    private static final long FIRST = 4901L;
    private static final long SECOND = 4902L;
    private static final long CONTROL = 4903L;
    private static final List<Long> LOANS = List.of(FIRST, SECOND, CONTROL);

    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final LoanArrearsAgingService service;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    @MockitoBean
    private BusinessEventNotifierService businessEventNotifierService;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        transaction().executeWithoutResult(status -> {
            for (final Long id : LOANS) {
                insertLoan(id);
                insertSentinel(id);
            }
        });
    }

    @AfterEach
    void cleanUp() {
        try {
            transaction().executeWithoutResult(status -> {
                queryFactory.delete(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoanRepaymentScheduleHistory).where(mLoanRepaymentScheduleHistory.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoan).where(mLoan.id.in(LOANS)).execute();
            });
        } finally {
            MoneyHelper.clearCacheForTenant("default");
            ThreadLocalContextUtil.reset();
        }
    }

    @Test
    void currentScheduleUpdatesExistingArrearsIncludingInterestOnlyBalances(final TestReporter reporter) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            final DatabaseMetaData database = connection.getMetaData();
            reporter.publishEntry("Database", database.getDatabaseProductName() + " " + database.getDatabaseProductVersion());
            reporter.publishEntry("Driver", database.getDriverName() + " " + database.getDriverVersion());
        }
        final Loan loan = loan(FIRST);
        final LocalDate due = BUSINESS_DATE.minusDays(3);
        final LoanRepaymentScheduleInstallment first = installment(loan, due, 10, 2, 3, 4);
        final LoanRepaymentScheduleInstallment second = installment(loan, due.plusDays(1), 5, 4, 2, 3);
        final LoanRepaymentScheduleInstallment today = installment(loan, BUSINESS_DATE, 100, 0, 0, 0);
        final LoanRepaymentScheduleInstallment future = installment(loan, BUSINESS_DATE.plusDays(1), 100, 0, 0, 0);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(second, today, first, future));
        service.updateLoanArrearsAgeingDetails(loan);
        transaction().executeWithoutResult(status -> assertRow(FIRST, "15", "6", "5", "7", "33", due));

        final LoanRepaymentScheduleInstallment interestOnly = installment(loan, due, 0, 7, 0, 0);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(interestOnly));
        service.updateLoanArrearsAgeingDetails(loan);
        transaction().executeWithoutResult(status -> {
            assertRow(FIRST, "0", "7", "0", "0", "7", due);
            assertAgeing(CONTROL, "99");
        });
    }

    @Test
    void originalScheduleUpdatesOnlyOutstandingPeriodsAfterPaymentAllocation() {
        final Loan loan = loan(FIRST);
        final LoanSummary summary = mock(LoanSummary.class);
        when(loan.getSummary()).thenReturn(summary);
        when(summary.getTotalPrincipalRepaid()).thenReturn(BigDecimal.ONE);
        when(summary.getTotalPrincipalWrittenOff()).thenReturn(BigDecimal.ZERO);
        when(summary.getTotalInterestRepaid()).thenReturn(BigDecimal.ZERO);
        when(summary.getTotalInterestWaived()).thenReturn(BigDecimal.ZERO);
        when(summary.getTotalFeeChargesRepaid()).thenReturn(BigDecimal.ZERO);
        when(summary.getTotalFeeChargesWaived()).thenReturn(BigDecimal.ZERO);
        when(summary.getTotalPenaltyChargesRepaid()).thenReturn(BigDecimal.ZERO);
        when(summary.getTotalPenaltyChargesWaived()).thenReturn(BigDecimal.ZERO);
        service.updateLoanArrearsAgeingDetailsWithOriginalSchedule(loan);
        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST, "99");
            insertHistory(1, "0.5", "0");
            insertHistory(2, "4.654321", "2");
        });
        service.updateLoanArrearsAgeingDetailsWithOriginalSchedule(loan);
        transaction().executeWithoutResult(status -> assertRow(FIRST, "4.154321", "2", "0", "0", "6.154321", BUSINESS_DATE.minusDays(6)));
        when(summary.getTotalPrincipalRepaid()).thenReturn(BigDecimal.TEN);
        service.updateLoanArrearsAgeingDetailsWithOriginalSchedule(loan);
        transaction().executeWithoutResult(status -> assertThat(ageingIds()).containsExactly(SECOND, CONTROL));
    }

    @Test
    void collectsOrderedUpdatesWithoutWritingAndKeepsMissingIdsAsNoOps() {
        final LocalDate due = LocalDate.of(2024, 2, 29);
        final List<LoanSchedulePeriodData> periods = List.of(period(due.minusDays(1), "25", "25", "7", true),
                period(due, "9.123456", "2", "3", false));
        final List<String> statements = new ArrayList<>();
        service.createInsertStatements(statements, Map.of(SECOND, periods), false);
        service.createInsertStatements(statements, Map.of(), false);
        final Map<Long, List<LoanSchedulePeriodData>> schedules = new LinkedHashMap<>();
        schedules.put(FIRST, periods);
        schedules.put(CONTROL, List.of(period(due, "0", "0", "4", false)));
        schedules.put(SECOND, List.of(period(due, "5", "1", "1", false)));
        schedules.put(-1L, periods);
        schedules.put(null, periods);
        service.createInsertStatements(statements, schedules, false);
        assertThat(statements).hasSize(5).allSatisfy(sql -> assertThat(sql).doesNotContain("?"));
        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST, "99");
            assertAgeing(SECOND, "99");
            assertThat(jdbcTemplate.update(statements.getFirst())).isOne();
            assertRow(SECOND, "7.123456", "3", "1", "2", "13.123456", due);
            assertAgeing(FIRST, "99");
            assertThat(jdbcTemplate.update(statements.get(1))).isOne();
            assertRow(FIRST, "7.123456", "3", "1", "2", "13.123456", due);
            assertThat(jdbcTemplate.update(statements.get(2))).isOne();
            assertThat(jdbcTemplate.update(statements.get(3))).isZero();
            assertThat(jdbcTemplate.update(statements.getLast())).isZero();
            assertRow(SECOND, "4", "1", "1", "2", "8", due);
            assertAgeing(CONTROL, "99");
        });
    }

    @Test
    @ResourceLock(Resources.TIME_ZONE)
    void preservesCalendarDateSkippedByJvmTimeZone() {
        final LocalDate due = LocalDate.of(2011, 12, 30);
        final List<String> statements = new ArrayList<>();
        final TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"));
            service.createInsertStatements(statements, Map.of(FIRST, List.of(period(due, "8", "1", "0", false))), false);
        } finally {
            TimeZone.setDefault(previous);
        }
        assertThat(jdbcTemplate.update(statements.getFirst())).isOne();
        transaction().executeWithoutResult(status -> assertThat(queryFactory.select(mLoanArrearsAging.overdueSinceDateDerived.stringValue())
                .from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(FIRST)).fetchOne()).isEqualTo(due.toString()));
    }

    @Test
    void updateSeesAnUncommittedRowAndFollowsCallerRollbackAndCommit() {
        final Loan loan = loan(FIRST);
        final LocalDate due = BUSINESS_DATE.minusDays(2);
        final LoanRepaymentScheduleInstallment installment = installment(loan, due, 6, 3, 2, 1);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(installment));
        transaction()
                .executeWithoutResult(status -> queryFactory.delete(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(FIRST)).execute());
        transaction().executeWithoutResult(status -> {
            insertSentinel(FIRST);
            service.updateLoanArrearsAgeingDetails(loan);
            assertAgeing(FIRST, "12");
            status.setRollbackOnly();
        });
        transaction().executeWithoutResult(status -> {
            assertThat(ageingIds()).containsExactly(SECOND, CONTROL);
            insertSentinel(FIRST);
            service.updateLoanArrearsAgeingDetails(loan);
        });
        transaction().executeWithoutResult(status -> assertAgeing(FIRST, "12"));
    }

    private List<Long> ageingIds() {
        return queryFactory.select(mLoanArrearsAging.loanId).from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(LOANS))
                .orderBy(mLoanArrearsAging.loanId.asc()).fetch();
    }

    private void assertRow(final long id, final String principal, final String interest, final String fee, final String penalty,
            final String total, final LocalDate due) {
        final Tuple row = queryFactory
                .select(mLoanArrearsAging.principalOverdueDerived, mLoanArrearsAging.interestOverdueDerived,
                        mLoanArrearsAging.feeChargesOverdueDerived, mLoanArrearsAging.penaltyChargesOverdueDerived,
                        mLoanArrearsAging.totalOverdueDerived, mLoanArrearsAging.overdueSinceDateDerived)
                .from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(id)).fetchOne();
        assertThat(row).isNotNull();
        assertThat(row.get(mLoanArrearsAging.principalOverdueDerived)).isEqualByComparingTo(principal);
        assertThat(row.get(mLoanArrearsAging.interestOverdueDerived)).isEqualByComparingTo(interest);
        assertThat(row.get(mLoanArrearsAging.feeChargesOverdueDerived)).isEqualByComparingTo(fee);
        assertThat(row.get(mLoanArrearsAging.penaltyChargesOverdueDerived)).isEqualByComparingTo(penalty);
        assertThat(row.get(mLoanArrearsAging.totalOverdueDerived)).isEqualByComparingTo(total);
        assertThat(row.get(mLoanArrearsAging.overdueSinceDateDerived)).isEqualTo(Date.valueOf(due));
    }

    private static Loan loan(final long id) {
        final Loan loan = mock(Loan.class);
        when(loan.getId()).thenReturn(id);
        when(loan.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, 1));
        return loan;
    }

    private static LoanRepaymentScheduleInstallment installment(final Loan loan, final LocalDate due, final int principal,
            final int interest, final int fee, final int penalty) {
        return new LoanRepaymentScheduleInstallment(loan, 1, due.minusMonths(1), due, BigDecimal.valueOf(principal),
                BigDecimal.valueOf(interest), BigDecimal.valueOf(fee), BigDecimal.valueOf(penalty), false, null);
    }

    private static LoanSchedulePeriodData period(final LocalDate due, final String principal, final String paid, final String interest,
            final boolean complete) {
        return LoanSchedulePeriodData.builder().dueDate(due).complete(complete).principalDue(new BigDecimal(principal))
                .principalPaid(new BigDecimal(paid)).interestDue(new BigDecimal(interest)).interestPaid(BigDecimal.ZERO)
                .feeChargesDue(BigDecimal.ONE).feeChargesPaid(BigDecimal.ZERO).penaltyChargesDue(BigDecimal.valueOf(2))
                .penaltyChargesPaid(BigDecimal.ZERO).build();
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactionManager);
    }

    private void insertHistory(final int installment, final String principal, final String interest) {
        final LocalDate due = BUSINESS_DATE.minusDays(8 - installment);
        queryFactory.insert(mLoanRepaymentScheduleHistory).set(mLoanRepaymentScheduleHistory.loanId, FIRST)
                .set(mLoanRepaymentScheduleHistory.installment, installment).set(mLoanRepaymentScheduleHistory.version, 1)
                .set(mLoanRepaymentScheduleHistory.fromdate, Date.valueOf(due.minusMonths(1)))
                .set(mLoanRepaymentScheduleHistory.duedate, Date.valueOf(due))
                .set(mLoanRepaymentScheduleHistory.principalAmount, new BigDecimal(principal))
                .set(mLoanRepaymentScheduleHistory.interestAmount, new BigDecimal(interest))
                .set(mLoanRepaymentScheduleHistory.createdOnUtc, AUDIT_TIME)
                .set(mLoanRepaymentScheduleHistory.lastModifiedOnUtc, AUDIT_TIME).execute();
    }

    private void assertAgeing(final long id, final String amount) {
        assertThat(queryFactory.select(mLoanArrearsAging.totalOverdueDerived).from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(id))
                .fetchOne()).isEqualByComparingTo(amount);
    }

    private void insertLoan(final long id) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "arrears-" + id).set(mLoan.loanStatusId, 300)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 5)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, AUDIT_TIME)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, AUDIT_TIME).set(mLoan.graceOnArrearsAgeing, 0)
                .set(mLoan.principalRepaidDerived, BigDecimal.ZERO).set(mLoan.principalWrittenoffDerived, BigDecimal.ZERO)
                .set(mLoan.interestRepaidDerived, BigDecimal.ZERO).set(mLoan.interestWaivedDerived, BigDecimal.ZERO)
                .set(mLoan.feeChargesRepaidDerived, BigDecimal.ZERO).set(mLoan.feeChargesWaivedDerived, BigDecimal.ZERO)
                .set(mLoan.penaltyChargesRepaidDerived, BigDecimal.ZERO).set(mLoan.penaltyChargesWaivedDerived, BigDecimal.ZERO).execute();
    }

    private void insertSentinel(final long id) {
        queryFactory.insert(mLoanArrearsAging).set(mLoanArrearsAging.loanId, id)
                .set(mLoanArrearsAging.principalOverdueDerived, new BigDecimal("99"))
                .set(mLoanArrearsAging.totalOverdueDerived, new BigDecimal("99"))
                .set(mLoanArrearsAging.overdueSinceDateDerived, Date.valueOf(BUSINESS_DATE.withDayOfMonth(9))).execute();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class GeneratorConfiguration {

        @Bean
        DatabaseSpecificSQLGenerator sqlGenerator(@Value("${spring.datasource.platform}") final String platform) {
            final DatabaseTypeResolver resolver = mock(DatabaseTypeResolver.class);
            final boolean postgresql = "postgresql".equals(platform);
            when(resolver.isPostgreSQL()).thenReturn(postgresql);
            when(resolver.isMySQL()).thenReturn(!postgresql);
            return new DatabaseSpecificSQLGenerator(resolver, mock(RoutingDataSource.class));
        }
    }
}
