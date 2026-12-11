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

import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanArrearsAging.mLoanArrearsAging;
import static org.apache.fineract.query.QMLoanRepaymentSchedule.mLoanRepaymentSchedule;
import static org.apache.fineract.query.QMLoanRepaymentScheduleHistory.mLoanRepaymentScheduleHistory;
import static org.apache.fineract.query.QMProductLoan.mProductLoan;
import static org.apache.fineract.query.QMProductLoanRecalculationDetails.mProductLoanRecalculationDetails;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.event.business.service.BusinessEventNotifierService;
import org.apache.fineract.organisation.monetary.domain.MoneyHelper;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingServiceImpl;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestReporter;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ LoanArrearsAgeingUpdateHandler.class, LoanArrearsAgingServiceImpl.class,
        OriginalScheduleLoanIdLookupDatabaseTest.GeneratorConfiguration.class })
class OriginalScheduleLoanIdLookupDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2025, 6, 15);
    private static final Timestamp AUDIT_TIME = Timestamp.valueOf("2025-06-15 12:00:00");
    private static final long ORIGINAL_PRODUCT = 3910L;
    private static final long OTHER_PRODUCT = 3911L;
    private static final long FIRST = 3901L;
    private static final long SECOND = 3902L;
    private static final long CONTROL = 3903L;
    private static final List<Long> LOANS = List.of(FIRST, SECOND, CONTROL);

    private final DataSource dataSource;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final LoanArrearsAgeingUpdateHandler handler;

    @MockitoSpyBean
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private BusinessEventNotifierService businessEventNotifierService;

    @BeforeEach
    void setBusinessDate() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE));
        MoneyHelper.initializeTenantRoundingMode("default", 4);
        transaction().executeWithoutResult(status -> insertProduct(ORIGINAL_PRODUCT, "O039", true));
    }

    @AfterEach
    void cleanUp() {
        try {
            transaction().executeWithoutResult(status -> {
                queryFactory.delete(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoanRepaymentScheduleHistory).where(mLoanRepaymentScheduleHistory.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoanRepaymentSchedule).where(mLoanRepaymentSchedule.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoan).where(mLoan.id.in(LOANS)).execute();
                queryFactory.delete(mProductLoanRecalculationDetails)
                        .where(mProductLoanRecalculationDetails.productId.in(ORIGINAL_PRODUCT, OTHER_PRODUCT)).execute();
                queryFactory.delete(mProductLoan).where(mProductLoan.id.in(ORIGINAL_PRODUCT, OTHER_PRODUCT)).execute();
            });
        } finally {
            MoneyHelper.clearCacheForTenant("default");
            ThreadLocalContextUtil.reset();
        }
    }

    @Test
    void lookupRetainsBulkAndTargetedBindingShapes(final TestReporter reporter) throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            final DatabaseMetaData database = connection.getMetaData();
            reporter.publishEntry("Database", database.getDatabaseProductName() + " " + database.getDatabaseProductVersion());
            reporter.publishEntry("Driver", database.getDriverName() + " " + database.getDriverVersion());
        }
        handler.findAllLoanIdsWithOriginalSchedule();
        handler.findLoanIdsWithOriginalSchedule(Collections.singletonList(null));
        final ArgumentCaptor<String> bulkSql = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<String> targetedSql = ArgumentCaptor.forClass(String.class);
        final ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).queryForList(bulkSql.capture(), eq(Long.class));
        verify(jdbcTemplate).queryForList(targetedSql.capture(), arguments.capture(), eq(new int[] { Types.BIGINT }), eq(Long.class));
        assertThat(bulkSql.getValue()).doesNotContain("?");
        assertThat(targetedSql.getValue().chars().filter(character -> character == '?').count()).isOne();
        assertThat(arguments.getValue()).hasSize(1);
        assertThat(arguments.getValue()[0]).isNull();
        reporter.publishEntry("Bulk SQL", bulkSql.getValue());
        reporter.publishEntry("Targeted SQL (BIGINT NULL)", targetedSql.getValue());
    }

    @Test
    void bulkRefreshGroupsCurrentInstalmentsAndWritesAmountsFromHistory() {
        transaction().executeWithoutResult(status -> {
            insertEligibleLoan(FIRST, 2, 12);
            insertSchedule(FIRST, 2, 11, "3", false);
            insertEligibleLoan(SECOND, null, 14);
            insertHistory(FIRST, "12");
            insertHistory(SECOND, "25");
            assertThat(handler.findAllLoanIdsWithOriginalSchedule()).containsExactlyInAnyOrder(FIRST, SECOND);
        });
        transaction().executeWithoutResult(status -> handler.updateLoanArrearsAgeingDetailsForAllLoans());
        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST, "12");
            assertAgeing(SECOND, "25");
        });
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = { 0, 2 })
    void selectsOnlyInstalmentsStrictlyBeforeEachLoansCutoff(final Integer grace) {
        final int cutoff = BUSINESS_DATE.getDayOfMonth() - (grace == null ? 0 : grace);
        transaction().executeWithoutResult(status -> {
            insertEligibleLoan(FIRST, grace, cutoff - 1);
            insertEligibleLoan(SECOND, grace, cutoff);
            insertEligibleLoan(CONTROL, grace, cutoff + 1);
            assertThat(handler.findAllLoanIdsWithOriginalSchedule()).containsExactly(FIRST);
            assertThat(handler.findLoanIdsWithOriginalSchedule(List.of(SECOND))).isEmpty();
        });
    }

    @Test
    void excludesInactiveCompletedMissingScheduleAndNonOriginalProducts() {
        transaction().executeWithoutResult(status -> {
            insertProduct(OTHER_PRODUCT, "N039", false);
            insertLoan(FIRST, 200, 0, ORIGINAL_PRODUCT);
            insertSchedule(FIRST, 1, 10, "9", false);
            insertLoan(SECOND, 300, 0, ORIGINAL_PRODUCT);
            insertSchedule(SECOND, 1, 10, "9", true);
            insertLoan(CONTROL, 300, 0, ORIGINAL_PRODUCT);
            assertThat(handler.findAllLoanIdsWithOriginalSchedule()).isEmpty();
            insertSchedule(CONTROL, 1, 10, "9", false);
            queryFactory.update(mLoan).set(mLoan.productId, OTHER_PRODUCT).where(mLoan.id.eq(CONTROL)).execute();
            assertThat(handler.findAllLoanIdsWithOriginalSchedule()).isEmpty();
            queryFactory.delete(mProductLoanRecalculationDetails).where(mProductLoanRecalculationDetails.productId.eq(OTHER_PRODUCT))
                    .execute();
            assertThat(handler.findAllLoanIdsWithOriginalSchedule()).isEmpty();
        });
    }

    @Test
    void targetedRefreshCommitsOnlyTheRequestedLoanAndAcceptsMissingAndNullIds() {
        transaction().executeWithoutResult(status -> {
            insertEligibleLoan(FIRST, 0, 10);
            insertEligibleLoan(SECOND, 0, 10);
            insertHistory(FIRST, "18");
            insertHistory(SECOND, "27");
            insertSentinel(SECOND);
        });
        assertThat(handler.findLoanIdsWithOriginalSchedule(List.of(FIRST))).containsExactly(FIRST);
        assertThat(handler.findLoanIdsWithOriginalSchedule(List.of(CONTROL))).isEmpty();
        assertThat(handler.findLoanIdsWithOriginalSchedule(Collections.singletonList(null))).isEmpty();
        transaction().executeWithoutResult(status -> {
            handler.updateLoanArrearsAgeingDetails(List.of(FIRST));
            handler.updateLoanArrearsAgeingDetails(List.of(CONTROL));
            handler.updateLoanArrearsAgeingDetails(Collections.singletonList(null));
        });
        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST, "18");
            assertAgeing(SECOND, "99");
        });
    }

    @Test
    void lookupSeesUncommittedScheduleChangeAndRefreshRollsBackWithIt() {
        transaction().executeWithoutResult(status -> {
            insertEligibleLoan(FIRST, 0, 15);
            insertHistory(FIRST, "31");
            insertSentinel(FIRST);
        });
        transaction().executeWithoutResult(status -> {
            queryFactory.update(mLoanRepaymentSchedule).set(mLoanRepaymentSchedule.duedate, Date.valueOf(BUSINESS_DATE.minusDays(1)))
                    .where(mLoanRepaymentSchedule.loanId.eq(FIRST)).execute();
            handler.updateLoanArrearsAgeingDetails(List.of(FIRST));
            assertAgeing(FIRST, "31");
            status.setRollbackOnly();
        });
        transaction().executeWithoutResult(status -> {
            assertThat(handler.findLoanIdsWithOriginalSchedule(List.of(FIRST))).isEmpty();
            assertAgeing(FIRST, "99");
        });
    }

    @Test
    void invalidArityPreservesEarlierBatchFailureAndRollsBackDeletions() {
        transaction().executeWithoutResult(status -> {
            insertEligibleLoan(FIRST, 0, 10);
            insertEligibleLoan(SECOND, 0, 10);
            insertSentinel(FIRST);
            insertSentinel(SECOND);
        });
        for (final List<Long> ids : List.of(List.<Long>of(), List.of(FIRST, SECOND), List.of(FIRST, FIRST))) {
            assertThatThrownBy(() -> handler.findLoanIdsWithOriginalSchedule(ids)).isInstanceOf(InvalidDataAccessApiUsageException.class);
            transaction().executeWithoutResult(status -> {
                if (ids.size() > 1 && isMariaDb()) {
                    assertMariaDbBatchFailure(ids);
                } else {
                    assertThatThrownBy(() -> handler.updateLoanArrearsAgeingDetails(ids))
                            .isInstanceOf(InvalidDataAccessApiUsageException.class);
                }
                assertThat(queryFactory.select(mLoanArrearsAging.loanId).from(mLoanArrearsAging)
                        .where(mLoanArrearsAging.loanId.in(FIRST, SECOND)).fetch())
                        .containsExactlyInAnyOrderElementsOf(List.of(FIRST, SECOND).stream().filter(id -> !ids.contains(id)).toList());
                status.setRollbackOnly();
            });
            transaction().executeWithoutResult(status -> {
                assertAgeing(FIRST, "99");
                assertAgeing(SECOND, "99");
            });
        }
    }

    @Test
    void earlierNonOriginalScheduleInsertFailureWinsForRepeatedEligibleLoan() {
        transaction().executeWithoutResult(status -> {
            insertLoan(FIRST, 300, 0, null);
            insertSchedule(FIRST, 1, 12, "8", false);
            insertSentinel(FIRST);
        });
        final List<Long> ids = List.of(FIRST, FIRST);
        if (isMariaDb()) {
            transaction().executeWithoutResult(status -> {
                assertMariaDbBatchFailure(ids);
                status.setRollbackOnly();
            });
        } else {
            assertThatThrownBy(() -> transaction().executeWithoutResult(status -> handler.updateLoanArrearsAgeingDetails(ids)))
                    .isInstanceOf(DuplicateKeyException.class);
        }
        transaction().executeWithoutResult(status -> assertAgeing(FIRST, "99"));
    }

    private static boolean isMariaDb() {
        return "mariadb".equals(System.getProperty("fineract.test.database"));
    }

    private void assertMariaDbBatchFailure(final List<Long> ids) {
        assertThatThrownBy(() -> handler.updateLoanArrearsAgeingDetails(ids)).rootCause().isInstanceOfSatisfying(SQLException.class,
                failure -> assertThat(failure.getErrorCode()).isEqualTo(1295));
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactionManager);
    }

    private void insertEligibleLoan(final long id, final Integer grace, final int dueDay) {
        insertLoan(id, 300, grace, ORIGINAL_PRODUCT);
        insertSchedule(id, 1, dueDay, "1", false);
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

    private void insertLoan(final long id, final int status, final Integer grace, final Long productId) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "arrears-" + id).set(mLoan.loanStatusId, status)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 5)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, AUDIT_TIME)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, AUDIT_TIME).set(mLoan.graceOnArrearsAgeing, grace)
                .set(mLoan.productId, productId).set(mLoan.principalRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.principalWrittenoffDerived, BigDecimal.ZERO).set(mLoan.interestRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.interestWaivedDerived, BigDecimal.ZERO).set(mLoan.feeChargesRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.feeChargesWaivedDerived, BigDecimal.ZERO).set(mLoan.penaltyChargesRepaidDerived, BigDecimal.ZERO)
                .set(mLoan.penaltyChargesWaivedDerived, BigDecimal.ZERO).execute();
    }

    private void insertProduct(final long id, final String name, final boolean originalSchedule) {
        queryFactory.insert(mProductLoan).set(mProductLoan.id, id).set(mProductLoan.shortName, name).set(mProductLoan.name, name)
                .set(mProductLoan.currencyCode, "USD").set(mProductLoan.currencyDigits, 2).set(mProductLoan.interestMethodEnum, 0)
                .set(mProductLoan.repayEvery, 1).set(mProductLoan.repaymentPeriodFrequencyEnum, 2).set(mProductLoan.numberOfRepayments, 5)
                .set(mProductLoan.amortizationMethodEnum, 1).set(mProductLoan.accountingType, 1).execute();
        queryFactory.insert(mProductLoanRecalculationDetails).set(mProductLoanRecalculationDetails.productId, id)
                .set(mProductLoanRecalculationDetails.compoundTypeEnum, 0).set(mProductLoanRecalculationDetails.rescheduleStrategyEnum, 1)
                .set(mProductLoanRecalculationDetails.restFrequencyTypeEnum, 1)
                .set(mProductLoanRecalculationDetails.arrearsBasedOnOriginalSchedule, originalSchedule).execute();
    }

    private void insertSchedule(final long id, final int installment, final int dueDay, final String amount, final boolean completed) {
        queryFactory.insert(mLoanRepaymentSchedule).set(mLoanRepaymentSchedule.loanId, id)
                .set(mLoanRepaymentSchedule.installment, installment)
                .set(mLoanRepaymentSchedule.duedate, Date.valueOf(BUSINESS_DATE.withDayOfMonth(dueDay)))
                .set(mLoanRepaymentSchedule.principalAmount, amount == null ? null : new BigDecimal(amount))
                .set(mLoanRepaymentSchedule.completedDerived, completed).set(mLoanRepaymentSchedule.createdBy, 1L)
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
