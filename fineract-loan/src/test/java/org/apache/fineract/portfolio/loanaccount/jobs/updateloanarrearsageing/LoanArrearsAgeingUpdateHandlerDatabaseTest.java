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
import static org.apache.fineract.query.QMProductLoan.mProductLoan;
import static org.apache.fineract.query.QMProductLoanRecalculationDetails.mProductLoanRecalculationDetails;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.matches;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.SQLExpressions;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.dml.SQLInsertClause;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.portfolio.loanaccount.service.LoanArrearsAgingService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ LoanArrearsAgeingUpdateHandler.class, LoanArrearsAgeingUpdateHandlerDatabaseTest.GeneratorConfiguration.class })
class LoanArrearsAgeingUpdateHandlerDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2025, 6, 15);
    private static final Timestamp AUDIT_TIME = Timestamp.valueOf("2025-06-15 12:00:00");
    private static final long FIRST_LOAN = 3801L;
    private static final long SECOND_LOAN = 3802L;
    private static final long INACTIVE_LOAN = 3803L;
    private static final long ORIGINAL_SCHEDULE_LOAN = 3804L;
    private static final long NO_OVERDUE_LOAN = 3805L;
    private static final long UNREQUESTED_LOAN = 3806L;
    private static final long CURRENT_PRODUCT = 3811L;
    private static final long ORIGINAL_PRODUCT = 3812L;
    private static final List<Long> LOANS = List.of(FIRST_LOAN, SECOND_LOAN, INACTIVE_LOAN, ORIGINAL_SCHEDULE_LOAN, NO_OVERDUE_LOAN,
            UNREQUESTED_LOAN);
    private static final List<Long> PRODUCTS = List.of(CURRENT_PRODUCT, ORIGINAL_PRODUCT);

    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final LoanArrearsAgeingUpdateHandler handler;
    private final JdbcTemplate jdbcTemplate;
    private final DatabaseSpecificSQLGenerator sqlGenerator;

    @MockitoBean
    private LoanArrearsAgingService loanArrearsAgingService;

    @BeforeEach
    void setBusinessDate() {
        ThreadLocalContextUtil.setBusinessDates(Map.of(BusinessDateType.BUSINESS_DATE, BUSINESS_DATE));
    }

    @AfterEach
    void cleanUp() {
        try {
            transaction().executeWithoutResult(status -> {
                queryFactory.delete(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoanRepaymentSchedule).where(mLoanRepaymentSchedule.loanId.in(LOANS)).execute();
                queryFactory.delete(mLoan).where(mLoan.id.in(LOANS)).execute();
                queryFactory.delete(mProductLoanRecalculationDetails).where(mProductLoanRecalculationDetails.productId.in(PRODUCTS))
                        .execute();
                queryFactory.delete(mProductLoan).where(mProductLoan.id.in(PRODUCTS)).execute();
            });
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    @Test
    void bulkRefreshAggregatesEachLoanAndAppliesItsGraceCutoff() {
        doAnswer(invocation -> {
            final List<String> statements = invocation.getArgument(0);
            final SQLInsertClause insert = queryFactory.insert(mLoanArrearsAging)
                    .columns(mLoanArrearsAging.loanId, mLoanArrearsAging.principalOverdueDerived, mLoanArrearsAging.totalOverdueDerived,
                            mLoanArrearsAging.overdueSinceDateDerived)
                    .select(SQLExpressions
                            .select(Expressions.constant(ORIGINAL_SCHEDULE_LOAN), mLoanArrearsAging.principalOverdueDerived,
                                    mLoanArrearsAging.principalOverdueDerived, mLoanArrearsAging.overdueSinceDateDerived)
                            .from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(FIRST_LOAN)));
            insert.setUseLiterals(true);
            statements.add(insert.getSQL().getFirst().getSQL());
            return null;
        }).when(loanArrearsAgingService).createInsertStatements(anyList(), anyMap(), eq(true));
        transaction().executeWithoutResult(status -> {
            insertProduct(CURRENT_PRODUCT, "Q038", false);
            insertProduct(ORIGINAL_PRODUCT, "Q039", true);
            insertLoan(FIRST_LOAN, 300, 2, CURRENT_PRODUCT);
            insertLoan(SECOND_LOAN, 300, null, null);
            insertLoan(INACTIVE_LOAN, 200, 0, null);
            insertLoan(ORIGINAL_SCHEDULE_LOAN, 300, 0, ORIGINAL_PRODUCT);
            insertLoan(NO_OVERDUE_LOAN, 300, 0, null);

            insertSchedule(FIRST_LOAN, 1, 11, "100.25", false);
            queryFactory.update(mLoanRepaymentSchedule).set(mLoanRepaymentSchedule.principalCompletedDerived, new BigDecimal("15"))
                    .set(mLoanRepaymentSchedule.principalWrittenoffDerived, new BigDecimal("5"))
                    .set(mLoanRepaymentSchedule.interestAmount, new BigDecimal("10.50"))
                    .set(mLoanRepaymentSchedule.interestCompletedDerived, new BigDecimal("1.20"))
                    .set(mLoanRepaymentSchedule.interestWrittenoffDerived, new BigDecimal("0.30"))
                    .set(mLoanRepaymentSchedule.interestWaivedDerived, new BigDecimal("3"))
                    .set(mLoanRepaymentSchedule.feeChargesAmount, new BigDecimal("3"))
                    .set(mLoanRepaymentSchedule.feeChargesCompletedDerived, new BigDecimal("0.40"))
                    .set(mLoanRepaymentSchedule.feeChargesWaivedDerived, new BigDecimal("0.10"))
                    .set(mLoanRepaymentSchedule.feeChargesWrittenoffDerived, BigDecimal.ONE)
                    .set(mLoanRepaymentSchedule.penaltyChargesAmount, new BigDecimal("1.25"))
                    .set(mLoanRepaymentSchedule.penaltyChargesCompletedDerived, new BigDecimal("0.50"))
                    .set(mLoanRepaymentSchedule.penaltyChargesWaivedDerived, new BigDecimal("0.20"))
                    .set(mLoanRepaymentSchedule.penaltyChargesWrittenoffDerived, new BigDecimal("0.05"))
                    .where(mLoanRepaymentSchedule.loanId.eq(FIRST_LOAN)).execute();
            insertSchedule(FIRST_LOAN, 2, 12, "10", false);
            insertSchedule(FIRST_LOAN, 3, 13, "999", false);
            insertSchedule(FIRST_LOAN, 4, 14, "999", false);
            insertSchedule(FIRST_LOAN, 5, 10, "999", true);
            insertSchedule(SECOND_LOAN, 1, 14, null, false);
            insertSchedule(INACTIVE_LOAN, 1, 10, "999", false);
            insertSchedule(ORIGINAL_SCHEDULE_LOAN, 1, 10, "999", false);
            insertSchedule(NO_OVERDUE_LOAN, 1, 15, "999", false);
            insertSentinel(NO_OVERDUE_LOAN);
        });

        transaction().executeWithoutResult(status -> handler.updateLoanArrearsAgeingDetailsForAllLoans());

        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST_LOAN, 11, "90.25", "6.00", "1.50", "0.50", "98.25");
            assertAgeing(SECOND_LOAN, 14, "0", "0", "0", "0", "0");
            assertAgeing(ORIGINAL_SCHEDULE_LOAN, 11, "90.25", "0", "0", "0", "90.25");
            assertThat(
                    queryFactory.select(mLoanArrearsAging.loanId).from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.in(LOANS)).fetch())
                    .containsExactlyInAnyOrder(FIRST_LOAN, SECOND_LOAN, ORIGINAL_SCHEDULE_LOAN);
        });
    }

    @Test
    void targetedRefreshCommitsOnlyTheRequestedLoan() {
        insertTargetedFixtures();

        transaction().executeWithoutResult(status -> {
            handler.updateLoanArrearsAgeingDetails(List.of(FIRST_LOAN));
            handler.updateLoanArrearsAgeingDetails(List.of(NO_OVERDUE_LOAN));
        });

        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST_LOAN, 12, "20", "0", "0", "0", "20");
            assertAgeing(SECOND_LOAN, 9, "99", "0", "0", "0", "99");
            assertThat(queryFactory.select(mLoanArrearsAging.loanId).from(mLoanArrearsAging)
                    .where(mLoanArrearsAging.loanId.eq(NO_OVERDUE_LOAN)).fetch()).isEmpty();
        });
    }

    @Test
    void targetedRefreshSeesUncommittedScheduleAndRollsBackWithIt() {
        insertTargetedFixtures();

        transaction().executeWithoutResult(status -> {
            queryFactory.update(mLoanRepaymentSchedule).set(mLoanRepaymentSchedule.principalAmount, new BigDecimal("40"))
                    .where(mLoanRepaymentSchedule.loanId.eq(FIRST_LOAN)).execute();

            handler.updateLoanArrearsAgeingDetails(List.of(FIRST_LOAN));

            assertAgeing(FIRST_LOAN, 12, "40", "0", "0", "0", "40");
            status.setRollbackOnly();
        });

        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST_LOAN, 9, "99", "0", "0", "0", "99");
            assertThat(queryFactory.select(mLoanRepaymentSchedule.principalAmount).from(mLoanRepaymentSchedule)
                    .where(mLoanRepaymentSchedule.loanId.eq(FIRST_LOAN)).fetchOne()).isEqualByComparingTo("20");
        });
    }

    @Test
    void emptyLoanListPreservesExistingAgeingRowsBeforeOriginalScheduleLookupRejectsArguments() {
        insertTargetedFixtures();

        transaction().executeWithoutResult(status -> {
            assertThatThrownBy(() -> handler.updateLoanArrearsAgeingDetails(List.of()))
                    .isInstanceOf(InvalidDataAccessApiUsageException.class).hasMessageContaining("args and argTypes");

            assertAgeing(FIRST_LOAN, 9, "99", "0", "0", "0", "99");
            assertAgeing(SECOND_LOAN, 9, "99", "0", "0", "0", "99");
        });
    }

    // MariaDB rejects the INSERT ... SELECT batch with error 1295 before the original-schedule lookup.
    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mariadb")
    void refreshesEachDistinctRequestedLoanBeforeOriginalScheduleLookupRejectsArguments() {
        insertTargetedFixtures();
        transaction().executeWithoutResult(status -> {
            insertLoan(UNREQUESTED_LOAN, 300, 0, null);
            insertSchedule(UNREQUESTED_LOAN, 1, 12, "50", false);
            insertSentinel(UNREQUESTED_LOAN);
        });

        transaction().executeWithoutResult(status -> {
            assertThatThrownBy(() -> handler.updateLoanArrearsAgeingDetails(List.of(SECOND_LOAN, FIRST_LOAN)))
                    .isInstanceOf(InvalidDataAccessApiUsageException.class).hasMessageContaining("args and argTypes");

            assertAgeing(FIRST_LOAN, 12, "20", "0", "0", "0", "20");
            assertAgeing(SECOND_LOAN, 12, "30", "0", "0", "0", "30");
            assertAgeing(UNREQUESTED_LOAN, 9, "99", "0", "0", "0", "99");
            status.setRollbackOnly();
        });
    }

    @Test
    void targetedRefreshPreservesUnclassifiedInsertFailureAndRollsBackDeletion() {
        insertTargetedFixtures();
        final SQLException failure = new SQLException("Unclassified insert failure", "HY000");
        assertThatThrownBy(
                () -> transaction().executeWithoutResult(status -> jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
                    final Connection failingConnection = mock(Connection.class, delegatesTo(connection));
                    JdbcUtils.closeStatement(doThrow(failure).when(failingConnection)
                            .prepareStatement(matches("(?is)^\\s*insert into .*m_loan_arrears_aging.*")));
                    final JdbcTemplate failingJdbc = new JdbcTemplate(new SingleConnectionDataSource(failingConnection, true));
                    new LoanArrearsAgeingUpdateHandler(failingJdbc, sqlGenerator, loanArrearsAgingService, queryFactory)
                            .updateLoanArrearsAgeingDetails(List.of(FIRST_LOAN));
                    return null;
                }))).isInstanceOf(UncategorizedSQLException.class).cause().isSameAs(failure);

        transaction().executeWithoutResult(status -> assertAgeing(FIRST_LOAN, 9, "99", "0", "0", "0", "99"));
    }

    // MariaDB rejects the INSERT ... SELECT batch with error 1295 before checking for duplicates.
    @Test
    @DisabledIfSystemProperty(named = "fineract.test.database", matches = "mariadb")
    void repeatedEligibleLoanIdFailsTheSecondInsertAndRollsBackTheRefresh() {
        insertTargetedFixtures();

        assertThatThrownBy(
                () -> transaction().executeWithoutResult(status -> handler.updateLoanArrearsAgeingDetails(List.of(FIRST_LOAN, FIRST_LOAN))))
                .isInstanceOf(DuplicateKeyException.class);

        transaction().executeWithoutResult(status -> {
            assertAgeing(FIRST_LOAN, 9, "99", "0", "0", "0", "99");
            assertAgeing(SECOND_LOAN, 9, "99", "0", "0", "0", "99");
        });
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactionManager);
    }

    private void insertTargetedFixtures() {
        transaction().executeWithoutResult(status -> {
            insertLoan(FIRST_LOAN, 300, 0, null);
            insertLoan(SECOND_LOAN, 300, 0, null);
            insertSchedule(FIRST_LOAN, 1, 12, "20", false);
            insertSchedule(SECOND_LOAN, 1, 12, "30", false);
            insertSentinel(FIRST_LOAN);
            insertSentinel(SECOND_LOAN);
        });
    }

    private void insertLoan(final long id, final int status, final Integer grace, final Long productId) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "arrears-" + id).set(mLoan.loanStatusId, status)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 5)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, AUDIT_TIME)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, AUDIT_TIME).set(mLoan.graceOnArrearsAgeing, grace)
                .set(mLoan.productId, productId).execute();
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

    private void assertAgeing(final long id, final int dueDay, final String principal, final String interest, final String fees,
            final String penalties, final String total) {
        final Tuple row = queryFactory
                .select(mLoanArrearsAging.principalOverdueDerived, mLoanArrearsAging.interestOverdueDerived,
                        mLoanArrearsAging.feeChargesOverdueDerived, mLoanArrearsAging.penaltyChargesOverdueDerived,
                        mLoanArrearsAging.totalOverdueDerived, mLoanArrearsAging.overdueSinceDateDerived)
                .from(mLoanArrearsAging).where(mLoanArrearsAging.loanId.eq(id)).fetchOne();
        assertThat(row).as("arrears ageing for loan %s", id).isNotNull();
        assertThat(row.get(mLoanArrearsAging.principalOverdueDerived)).isEqualByComparingTo(principal);
        assertThat(row.get(mLoanArrearsAging.interestOverdueDerived)).isEqualByComparingTo(interest);
        assertThat(row.get(mLoanArrearsAging.feeChargesOverdueDerived)).isEqualByComparingTo(fees);
        assertThat(row.get(mLoanArrearsAging.penaltyChargesOverdueDerived)).isEqualByComparingTo(penalties);
        assertThat(row.get(mLoanArrearsAging.totalOverdueDerived)).isEqualByComparingTo(total);
        assertThat(row.get(mLoanArrearsAging.overdueSinceDateDerived)).isEqualTo(Date.valueOf(BUSINESS_DATE.withDayOfMonth(dueDay)));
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
