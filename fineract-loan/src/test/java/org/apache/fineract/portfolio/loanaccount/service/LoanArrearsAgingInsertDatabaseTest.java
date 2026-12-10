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

import static java.sql.Statement.EXECUTE_FAILED;
import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanArrearsAging.mLoanArrearsAging;
import static org.apache.fineract.query.QMLoanRepaymentSchedule.mLoanRepaymentSchedule;
import static org.apache.fineract.query.QMLoanRepaymentScheduleHistory.mLoanRepaymentScheduleHistory;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;
import static org.apache.fineract.query.QMProductLoanRecalculationDetails.mProductLoanRecalculationDetails;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatObject;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.BatchUpdateException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.exception.ExceptionUtils;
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
import org.apache.fineract.portfolio.loanaccount.jobs.updateloanarrearsageing.LoanArrearsAgeingUpdateHandler;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ LoanArrearsAgeingUpdateHandler.class, LoanArrearsAgingServiceImpl.class,
        LoanArrearsAgingInsertDatabaseTest.GeneratorConfiguration.class })
class LoanArrearsAgingInsertDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2025, 6, 15);
    private static final Timestamp AUDIT_TIME = Timestamp.valueOf("2025-06-15 12:00:00");
    private static final long ORIGINAL_PRODUCT = 4810L;
    private static final long FIRST = 4801L;
    private static final long SECOND = 4802L;
    private static final long CONTROL = 4803L;
    private static final List<Long> LOANS = List.of(FIRST, SECOND, CONTROL);

    private final DataSource dataSource;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final LoanArrearsAgeingUpdateHandler handler;
    private final LoanArrearsAgingService service;
    private final JdbcTemplate jdbcTemplate;

    @MockitoBean
    private BusinessEventNotifierService businessEventNotifierService;

    @BeforeEach
    void setBusinessDate() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        transaction().executeWithoutResult(status -> insertOriginalProduct());
    }

    @AfterEach
    void cleanUp() {
        try {
            transaction().executeWithoutResult(status -> {
                queryFactory.delete(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoanRepaymentScheduleHistory).where(mLoanRepaymentScheduleHistory.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoanRepaymentSchedule).where(mLoanRepaymentSchedule.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoan).where(mLoan.id.in(LOANS)).execute();
                queryFactory.delete(mProductLoanRecalculationDetails).where(mProductLoanRecalculationDetails.productId.eq(ORIGINAL_PRODUCT))
                        .execute();
                queryFactory.delete(mProductLoan).where(mProductLoan.id.eq(ORIGINAL_PRODUCT)).execute();
            });
        } finally {
            MoneyHelper.clearCacheForTenant("default");
            ThreadLocalContextUtil.reset();
        }
    }

    @Test
    void currentScheduleInsertsAllComponentsAndPreservesUpdateAndDeleteBranches() {
        transaction().executeWithoutResult(status -> {
            insertLoan(FIRST, ORIGINAL_PRODUCT);
            insertLoan(CONTROL, ORIGINAL_PRODUCT);
            insertSentinel(CONTROL);
        });
        final Loan loan = loan(FIRST);
        final LocalDate due = BUSINESS_DATE.minusDays(3);
        final LoanRepaymentScheduleInstallment first = installment(loan, due, 10, 2, 3, 4);
        final LoanRepaymentScheduleInstallment second = installment(loan, due.plusDays(1), 5, 4, 3, 2);
        final LoanRepaymentScheduleInstallment today = installment(loan, BUSINESS_DATE, 100, 0, 0, 0);
        final LoanRepaymentScheduleInstallment future = installment(loan, BUSINESS_DATE.plusDays(1), 100, 0, 0, 0);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(second, today, first, future));
        service.updateLoanArrearsAgeingDetails(loan);
        transaction().executeWithoutResult(status -> assertRow(FIRST, "15", "6", "6", "6", "33", due));

        final LoanRepaymentScheduleInstallment interestOnly = installment(loan, due, 0, 7, 0, 0);
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(interestOnly));
        service.updateLoanArrearsAgeingDetails(loan);
        transaction().executeWithoutResult(status -> assertRow(FIRST, "0", "7", "0", "0", "7", due));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(today));
        service.updateLoanArrearsAgeingDetails(loan);
        service.updateLoanArrearsAgeingDetails(null);
        transaction().executeWithoutResult(status -> assertThat(ageingIds()).containsExactly(CONTROL));
        when(loan.getRepaymentScheduleInstallments()).thenReturn(List.of(interestOnly));
        service.updateLoanArrearsAgeingDetails(loan);
        transaction().executeWithoutResult(status -> {
            assertRow(FIRST, "0", "7", "0", "0", "7", due);
            assertAgeing(CONTROL, "99");
        });
    }

    @Test
    void originalScheduleSingleLoanUsesHistoryAndPaymentAllocation() {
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
        transaction().executeWithoutResult(status -> {
            insertLoan(FIRST, ORIGINAL_PRODUCT);
            service.updateLoanArrearsAgeingDetailsWithOriginalSchedule(loan);
            assertThat(ageingIds()).isEmpty();
            insertHistory(FIRST, "13.654321");
        });
        service.updateLoanArrearsAgeingDetailsWithOriginalSchedule(loan);
        transaction().executeWithoutResult(status -> assertRow(FIRST, "12.654321", "0", "0", "0", "12.654321", BUSINESS_DATE.minusDays(6)));
    }

    @Test
    void collectsExecutableStatementsOutsideATransactionInInputOrder() {
        transaction().executeWithoutResult(status -> {
            for (final Long id : LOANS) {
                insertLoan(id, ORIGINAL_PRODUCT);
            }
        });
        final LocalDate due = LocalDate.of(2024, 12, 31);
        final LoanSchedulePeriodData partial = period(due, "9.123456", "2", "3", false);
        final LoanSchedulePeriodData second = period(due.plusDays(1), "4", "1", "2", false);
        final LoanSchedulePeriodData complete = period(due.minusDays(1), "20", "20", "0", true);
        final Map<Long, List<LoanSchedulePeriodData>> schedules = new LinkedHashMap<>();
        schedules.put(SECOND, List.of(complete, second, partial));
        schedules.put(CONTROL, List.of(period(due, "0", "0", "4", false)));
        schedules.put(FIRST, List.of(second));
        final List<String> statements = new ArrayList<>();
        service.createInsertStatements(statements, Map.of(CONTROL, List.of(second)), true);
        service.createInsertStatements(statements, Map.of(), true);
        service.createInsertStatements(statements, schedules, true);
        assertThat(statements).hasSize(3).allSatisfy(sql -> assertThat(sql).doesNotContain("?"));
        transaction().executeWithoutResult(status -> {
            assertThat(ageingIds()).isEmpty();
            assertThat(jdbcTemplate.update(statements.getFirst())).isOne();
            assertThat(ageingIds()).containsExactly(CONTROL);
            assertThat(jdbcTemplate.update(statements.get(1))).isOne();
            assertRow(SECOND, "10.123456", "5", "2", "4", "21.123456", due);
            assertThat(jdbcTemplate.update(statements.getLast())).isOne();
            status.setRollbackOnly();
        });
        transaction().executeWithoutResult(status -> {
            assertThat(ageingIds()).isEmpty();
            assertThat(jdbcTemplate.batchUpdate(statements.toArray(String[]::new))).hasSize(3);
        });
        transaction().executeWithoutResult(status -> {
            assertRow(SECOND, "10.123456", "5", "2", "4", "21.123456", due);
            assertRow(FIRST, "3", "2", "1", "2", "8", due.plusDays(1));
        });
    }

    @Test
    @ResourceLock(Resources.TIME_ZONE)
    void insertAndUpdatePreserveALocalDateSkippedByTheJvmTimeZone() {
        final LocalDate due = LocalDate.of(2011, 12, 30);
        final List<LoanSchedulePeriodData> periods = List.of(period(due, "8", "1", "0", false));
        final List<String> statements = new ArrayList<>();
        final TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"));
            service.createInsertStatements(statements, Map.of(FIRST, periods), true);
            service.createInsertStatements(statements, Map.of(SECOND, periods), false);
        } finally {
            TimeZone.setDefault(previous);
        }
        transaction().executeWithoutResult(status -> {
            insertLoan(FIRST, ORIGINAL_PRODUCT);
            insertLoan(SECOND, ORIGINAL_PRODUCT);
            insertSentinel(SECOND);
            assertThat(jdbcTemplate.batchUpdate(statements.toArray(String[]::new))).hasSize(2);
            assertThat(queryFactory.select(mLoanArrearsAging.overdueSinceDateDerived.stringValue()).from(mLoanArrearsAging)
                    .where(mLoanArrearsAging.loanId.in(FIRST, SECOND)).orderBy(mLoanArrearsAging.loanId.asc()).fetch())
                    .containsExactly(due.toString(), due.toString());
        });
    }

    @Test
    void invalidRowsFailAtSubmissionAndDuplicateBatchRollsBack() throws SQLException {
        final boolean postgres;
        try (Connection connection = dataSource.getConnection()) {
            postgres = "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName());
        }
        transaction().executeWithoutResult(status -> {
            insertLoan(FIRST, ORIGINAL_PRODUCT);
            insertLoan(CONTROL, ORIGINAL_PRODUCT);
            insertSentinel(CONTROL);
        });
        final List<LoanSchedulePeriodData> periods = List.of(period(BUSINESS_DATE.minusDays(1), "8", "1", "0", false));
        final List<String> statements = new ArrayList<>();
        service.createInsertStatements(statements, Collections.singletonMap(null, periods), true);
        assertThatThrownBy(() -> jdbcTemplate.update(statements.getFirst())).isInstanceOf(DataIntegrityViolationException.class);
        statements.clear();
        service.createInsertStatements(statements, Map.of(FIRST, periods), true);
        service.createInsertStatements(statements, Map.of(FIRST, periods), true);
        assertThat(statements).hasSize(2);
        assertThatThrownBy(() -> transaction().executeWithoutResult(status -> jdbcTemplate.batchUpdate(statements.toArray(String[]::new))))
                .isInstanceOf(DataIntegrityViolationException.class).satisfies(error -> {
                    final BatchUpdateException failure = ExceptionUtils.throwableOfType(error, BatchUpdateException.class);
                    assertThatObject(failure).isNotNull();
                    assertThat(failure.getUpdateCounts()).containsExactly(postgres ? EXECUTE_FAILED : 1, EXECUTE_FAILED);
                });
        transaction().executeWithoutResult(status -> assertThat(ageingIds()).containsExactly(CONTROL));
        assertThatThrownBy(() -> jdbcTemplate.batchUpdate(statements.toArray(String[]::new)))
                .isInstanceOf(DataIntegrityViolationException.class);
        transaction().executeWithoutResult(status -> {
            assertThat(ageingIds()).isEqualTo(postgres ? List.of(CONTROL) : List.of(FIRST, CONTROL));
            assertAgeing(CONTROL, "99");
        });
    }

    @Test
    void targetedAndBulkRefreshExecuteDeferredOriginalScheduleStatements(final TestReporter reporter) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            final DatabaseMetaData database = connection.getMetaData();
            reporter.publishEntry("Database", database.getDatabaseProductName() + " " + database.getDatabaseProductVersion());
            reporter.publishEntry("Driver", database.getDriverName() + " " + database.getDriverVersion());
        }
        transaction().executeWithoutResult(status -> {
            insertEligibleLoan(FIRST);
            insertHistory(FIRST, "18");
            insertLoan(SECOND, null);
            insertSchedule(SECOND, 5);
            insertSentinel(SECOND);
            handler.updateLoanArrearsAgeingDetails(List.of(FIRST));
            assertAgeing(FIRST, "18");
            assertAgeing(SECOND, "99");
        });
        transaction().executeWithoutResult(status -> handler.updateLoanArrearsAgeingDetailsForAllLoans());
        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST, "18");
            assertAgeing(SECOND, "5");
        });
    }

    @Test
    void invalidSelectedIdCountsRetainTheBaselineFailureAndRollback() {
        transaction().executeWithoutResult(status -> {
            insertEligibleLoan(FIRST);
            insertEligibleLoan(SECOND);
            insertSentinel(FIRST);
            insertSentinel(SECOND);
        });
        for (final List<Long> ids : List.of(List.<Long>of(), List.of(FIRST, SECOND), List.of(FIRST, FIRST))) {
            if (ids.size() > 1 && "mariadb".equals(System.getProperty("fineract.test.database"))) {
                assertThatThrownBy(() -> transaction().executeWithoutResult(status -> handler.updateLoanArrearsAgeingDetails(ids)))
                        .rootCause()
                        .isInstanceOfSatisfying(SQLException.class, failure -> assertThat(failure.getErrorCode()).isEqualTo(1295));
            } else {
                assertThatThrownBy(() -> transaction().executeWithoutResult(status -> handler.updateLoanArrearsAgeingDetails(ids)))
                        .isInstanceOf(InvalidDataAccessApiUsageException.class);
            }
            transaction().executeWithoutResult(status -> {
                assertAgeing(FIRST, "99");
                assertAgeing(SECOND, "99");
            });
        }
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

    private void insertEligibleLoan(final long id) {
        insertLoan(id, ORIGINAL_PRODUCT);
        insertSchedule(id, 1);
    }

    private void insertHistory(final long id, final String amount) {
        queryFactory.insert(mLoanRepaymentScheduleHistory).set(mLoanRepaymentScheduleHistory.loanId, id)
                .set(mLoanRepaymentScheduleHistory.installment, 1).set(mLoanRepaymentScheduleHistory.version, 1)
                .set(mLoanRepaymentScheduleHistory.fromdate, Date.valueOf(BUSINESS_DATE.minusDays(7)))
                .set(mLoanRepaymentScheduleHistory.duedate, Date.valueOf(BUSINESS_DATE.minusDays(6)))
                .set(mLoanRepaymentScheduleHistory.principalAmount, new BigDecimal(amount))
                .set(mLoanRepaymentScheduleHistory.createdOnUtc, AUDIT_TIME)
                .set(mLoanRepaymentScheduleHistory.lastModifiedOnUtc, AUDIT_TIME).execute();
    }

    private void assertAgeing(final long id, final String amount) {
        assertThat(queryFactory.select(mLoanArrearsAging.totalOverdueDerived).from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(id))
                .fetchOne()).isEqualByComparingTo(amount);
    }

    private void insertLoan(final long id, final Long productId) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "arrears-" + id).set(mLoan.loanStatusId, 300)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 5)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, AUDIT_TIME)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, AUDIT_TIME).set(mLoan.graceOnArrearsAgeing, 0)
                .set(mLoan.productId, productId).set(mLoan.principalRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.principalWrittenoffDerived, BigDecimal.ZERO).set(mLoan.interestRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.interestWaivedDerived, BigDecimal.ZERO).set(mLoan.feeChargesRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.feeChargesWaivedDerived, BigDecimal.ZERO).set(mLoan.penaltyChargesRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.penaltyChargesWaivedDerived, BigDecimal.ZERO).execute();
    }

    private void insertOriginalProduct() {
        queryFactory.insert(mProductLoan).set(mProductLoan.id, ORIGINAL_PRODUCT).set(mProductLoan.shortName, "O048")
                .set(mProductLoan.name, "Arrears insert test").set(mProductLoan.currencyCode, "USD").set(mProductLoan.currencyDigits, 2)
                .set(mProductLoan.interestMethodEnum, 0).set(mProductLoan.repayEvery, 1).set(mProductLoan.repaymentPeriodFrequencyEnum, 2)
                .set(mProductLoan.numberOfRepayments, 5).set(mProductLoan.amortizationMethodEnum, 1).set(mProductLoan.accountingType, 1)
                .execute();
        queryFactory.insert(mProductLoanRecalculationDetails).set(mProductLoanRecalculationDetails.productId, ORIGINAL_PRODUCT)
                .set(mProductLoanRecalculationDetails.compoundTypeEnum, 0).set(mProductLoanRecalculationDetails.rescheduleStrategyEnum, 1)
                .set(mProductLoanRecalculationDetails.restFrequencyTypeEnum, 1)
                .set(mProductLoanRecalculationDetails.arrearsBasedOnOriginalSchedule, true).execute();
    }

    private void insertSchedule(final long id, final int principal) {
        queryFactory.insert(mLoanRepaymentSchedule).set(mLoanRepaymentSchedule.loanId, id).set(mLoanRepaymentSchedule.installment, 1)
                .set(mLoanRepaymentSchedule.duedate, Date.valueOf(BUSINESS_DATE.minusDays(5)))
                .set(mLoanRepaymentSchedule.principalAmount, BigDecimal.valueOf(principal))
                .set(mLoanRepaymentSchedule.completedDerived, false).set(mLoanRepaymentSchedule.createdBy, 1L)
                .set(mLoanRepaymentSchedule.createdOnUtc, AUDIT_TIME).set(mLoanRepaymentSchedule.lastModifiedBy, 1L)
                .set(mLoanRepaymentSchedule.lastModifiedOnUtc, AUDIT_TIME).execute();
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
