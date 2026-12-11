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
package org.apache.fineract.cob.loan;

import static org.apache.fineract.cob.domain.LockOwner.LOAN_COB_CHUNK_PROCESSING;
import static org.apache.fineract.cob.domain.LockOwner.LOAN_INLINE_COB_PROCESSING;
import static org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType.COB_DATE;
import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanAccountLocks.mLoanAccountLocks;
import static org.apache.fineract.query.QMWcLoanAccountLocks.mWcLoanAccountLocks;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mockStatic;

import com.querydsl.core.Tuple;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.cob.domain.LockOwner;
import org.apache.fineract.cob.domain.LockingService;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(LoanLockingServiceImpl.class)
@MockitoBean(types = { DatabaseSpecificSQLGenerator.class, FineractProperties.class })
class LoanLockInsertDatabaseTest extends QuerydslDatabaseTest {

    private static final long FIRST = 6501L;
    private static final long SECOND = 6502L;
    private static final long CONTROL = 6503L;
    private static final List<Long> IDS = List.of(FIRST, SECOND, CONTROL);
    private static final LocalDate COB_DAY = LocalDate.of(2025, 6, 15);
    private static final Timestamp FIXTURE_TIME = Timestamp.valueOf(COB_DAY.atStartOfDay());
    private static final OffsetDateTime AUDIT_TIME = OffsetDateTime.parse("2025-06-16T12:34:56.123456Z");

    private final LockingService lockingService;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(Map.of(COB_DATE, COB_DAY));
        transaction().executeWithoutResult(status -> {
            for (final Long id : IDS) {
                queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "lock-insert-" + id).set(mLoan.loanStatusId, 300)
                        .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                        .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                        .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN)
                        .set(mLoan.interestMethodEnum, 0).set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2)
                        .set(mLoan.numberOfRepayments, 1).set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L)
                        .set(mLoan.createdOnUtc, FIXTURE_TIME).set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, FIXTURE_TIME)
                        .execute();
            }
            queryFactory.insert(mLoanAccountLocks).set(mLoanAccountLocks.loanId, CONTROL).set(mLoanAccountLocks.version, 7L)
                    .set(mLoanAccountLocks.lockOwner, LOAN_INLINE_COB_PROCESSING.name()).set(mLoanAccountLocks.lockPlacedOn, FIXTURE_TIME)
                    .execute();
            queryFactory.insert(mWcLoanAccountLocks).set(mWcLoanAccountLocks.loanId, FIRST).set(mWcLoanAccountLocks.version, 9L)
                    .set(mWcLoanAccountLocks.lockOwner, LOAN_INLINE_COB_PROCESSING.name())
                    .set(mWcLoanAccountLocks.lockPlacedOn, FIXTURE_TIME).execute();
        });
    }

    @AfterEach
    void tearDown() {
        try {
            transaction().executeWithoutResult(status -> {
                queryFactory.delete(mWcLoanAccountLocks).where(mWcLoanAccountLocks.loanId.eq(FIRST)).execute();
                queryFactory.delete(mLoanAccountLocks).where(mLoanAccountLocks.loanId.in(IDS)).execute();
                queryFactory.delete(mLoan).where(mLoan.id.in(IDS)).execute();
            });
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    @ParameterizedTest
    @EnumSource(value = LockOwner.class, names = { "LOAN_COB_CHUNK_PROCESSING", "LOAN_INLINE_COB_PROCESSING" })
    void insertsAllFiveValuesWithoutACallerTransaction(final LockOwner owner) {
        applyJdbcControlBatch(List.of(SECOND), owner);
        try (MockedStatic<DateUtils> dates = mockStatic(DateUtils.class)) {
            dates.when(DateUtils::getAuditOffsetDateTime).thenReturn(AUDIT_TIME);
            lockingService.applyLock(List.of(FIRST), owner);
        }
        transaction().executeWithoutResult(status -> {
            final Tuple row = queryFactory
                    .select(mLoanAccountLocks.version, mLoanAccountLocks.lockOwner, mLoanAccountLocks.lockPlacedOn,
                            mLoanAccountLocks.lockPlacedOnCobBusinessDate, mLoanAccountLocks.error, mLoanAccountLocks.stacktrace)
                    .from(mLoanAccountLocks).where(mLoanAccountLocks.loanId.eq(FIRST)).fetchOne();
            assertThat(row).isNotNull();
            assertThat(row.get(mLoanAccountLocks.version)).isEqualTo(1L);
            assertThat(row.get(mLoanAccountLocks.lockOwner)).isEqualTo(owner.name());
            assertThat(row.get(mLoanAccountLocks.lockPlacedOnCobBusinessDate)).isEqualTo(Date.valueOf(COB_DAY));
            final Timestamp baseline = queryFactory.select(mLoanAccountLocks.lockPlacedOn).from(mLoanAccountLocks)
                    .where(mLoanAccountLocks.loanId.eq(SECOND)).fetchOne();
            assertThat(baseline).isNotNull();
            assertThat(baseline.getNanos()).isEqualTo(AUDIT_TIME.getNano());
            assertThat(row.get(mLoanAccountLocks.lockPlacedOn).toInstant()).isEqualTo(baseline.toInstant());
            assertThat(row.get(mLoanAccountLocks.error)).isNull();
            assertThat(row.get(mLoanAccountLocks.stacktrace)).isNull();
        });
    }

    @Test
    void commitsLoanLocksWithAuditTimesInInputOrder() {
        final OffsetDateTime secondAuditTime = AUDIT_TIME.plusNanos(1_000);
        try (MockedStatic<DateUtils> dates = mockStatic(DateUtils.class)) {
            dates.when(DateUtils::getAuditOffsetDateTime).thenReturn(AUDIT_TIME, secondAuditTime);
            transaction().executeWithoutResult(status -> lockingService.applyLock(List.of(SECOND, FIRST), LOAN_COB_CHUNK_PROCESSING));
        }
        final List<Tuple> stored = transaction().execute(status -> queryFactory
                .select(mLoanAccountLocks.loanId, mLoanAccountLocks.version, mLoanAccountLocks.lockOwner, mLoanAccountLocks.lockPlacedOn,
                        mLoanAccountLocks.lockPlacedOnCobBusinessDate)
                .from(mLoanAccountLocks).where(mLoanAccountLocks.loanId.in(FIRST, SECOND)).fetch());
        assertThat(stored)
                .extracting(row -> row.get(mLoanAccountLocks.loanId), row -> row.get(mLoanAccountLocks.version),
                        row -> row.get(mLoanAccountLocks.lockOwner), row -> row.get(mLoanAccountLocks.lockPlacedOn).toInstant(),
                        row -> row.get(mLoanAccountLocks.lockPlacedOnCobBusinessDate).toLocalDate())
                .containsExactlyInAnyOrder(tuple(SECOND, 1L, LOAN_COB_CHUNK_PROCESSING.name(), AUDIT_TIME.toInstant(), COB_DAY),
                        tuple(FIRST, 1L, LOAN_COB_CHUNK_PROCESSING.name(), secondAuditTime.toInstant(), COB_DAY));
        assertThat(committedIds()).containsExactly(FIRST, SECOND, CONTROL);
        assertControls();
    }

    @Test
    void rollsBackACompletedBatch() {
        transaction().executeWithoutResult(status -> {
            lockingService.applyLock(List.of(SECOND, FIRST), LOAN_COB_CHUNK_PROCESSING);
            assertThat(lockIds()).containsExactly(FIRST, SECOND, CONTROL);
            status.setRollbackOnly();
        });
        assertThat(committedIds()).containsExactly(CONTROL);
        assertControls();
    }

    @ParameterizedTest
    @ValueSource(longs = { FIRST, CONTROL })
    void rollsBackAConflictAndCanRetry(final long conflictingId) {
        assertThatThrownBy(() -> transaction()
                .executeWithoutResult(status -> lockingService.applyLock(List.of(FIRST, conflictingId), LOAN_COB_CHUNK_PROCESSING)))
                .isInstanceOfSatisfying(DuplicateKeyException.class, failure -> assertConstraintError(failure, "23505", 1062));
        assertThat(committedIds()).containsExactly(CONTROL);
        assertControls();
        transaction().executeWithoutResult(status -> lockingService.applyLock(List.of(FIRST), LOAN_COB_CHUNK_PROCESSING));
        assertThat(committedIds()).containsExactly(FIRST, CONTROL);
    }

    @Test
    void preservesJdbcCommitOutcomeForConflictWithoutACallerTransaction() {
        final List<Long> requestedIds = List.of(FIRST, CONTROL);
        assertThatThrownBy(() -> applyJdbcControlBatch(requestedIds, LOAN_COB_CHUNK_PROCESSING))
                .isInstanceOfSatisfying(DuplicateKeyException.class, failure -> assertConstraintError(failure, "23505", 1062));
        final List<Long> baselineIds = committedIds();
        transaction()
                .executeWithoutResult(status -> queryFactory.delete(mLoanAccountLocks).where(mLoanAccountLocks.loanId.eq(FIRST)).execute());
        assertThatThrownBy(() -> lockingService.applyLock(requestedIds, LOAN_COB_CHUNK_PROCESSING))
                .isInstanceOfSatisfying(DuplicateKeyException.class, failure -> assertConstraintError(failure, "23505", 1062));
        assertThat(committedIds()).containsExactlyElementsOf(baselineIds);
        assertControls();
    }

    @Test
    void acceptsAnEmptyListWithoutReadingTheOwner() {
        lockingService.applyLock(List.of(), LOAN_COB_CHUNK_PROCESSING);
        lockingService.applyLock(List.of(), null);
        assertThat(committedIds()).containsExactly(CONTROL);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void requiresACobDateEvenWhenNoIdsAreRequested(final boolean empty) {
        ThreadLocalContextUtil.setBusinessDates(Map.of());
        assertThatThrownBy(() -> lockingService.applyLock(empty ? List.of() : List.of(FIRST), LOAN_COB_CHUNK_PROCESSING))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("COB_DATE");
        assertThat(committedIds()).containsExactly(CONTROL);
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void requiresAnInitializedDateContext(final boolean empty) {
        ThreadLocalContextUtil.reset();
        assertThatThrownBy(() -> lockingService.applyLock(empty ? List.of() : List.of(FIRST), LOAN_COB_CHUNK_PROCESSING))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Business dates cannot be null");
        assertThat(committedIds()).containsExactly(CONTROL);
    }

    @Test
    void rejectsNullInputListIdOrOwner() {
        assertThatThrownBy(() -> lockingService.applyLock(null, LOAN_COB_CHUNK_PROCESSING)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> lockingService.applyLock(Arrays.asList(FIRST, null), LOAN_COB_CHUNK_PROCESSING))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> lockingService.applyLock(List.of(FIRST), null)).isInstanceOf(NullPointerException.class);
        assertThat(committedIds()).containsExactly(CONTROL);
    }

    @Test
    void rejectsAMissingLoan() {
        assertThatThrownBy(() -> transaction()
                .executeWithoutResult(status -> lockingService.applyLock(List.of(FIRST, CONTROL + 1), LOAN_COB_CHUNK_PROCESSING)))
                .isExactlyInstanceOf(DataIntegrityViolationException.class)
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, failure -> assertConstraintError(failure, "23503", 1452));
        assertThat(committedIds()).containsExactly(CONTROL);
    }

    private String jdbcControlSql(final long id, final LockOwner owner) {
        return queryFactory.insert(mLoanAccountLocks).set(mLoanAccountLocks.loanId, id).set(mLoanAccountLocks.version, 1L)
                .set(mLoanAccountLocks.lockOwner, owner.name()).set(mLoanAccountLocks.lockPlacedOn, Timestamp.from(AUDIT_TIME.toInstant()))
                .set(mLoanAccountLocks.lockPlacedOnCobBusinessDate, Date.valueOf(COB_DAY)).getSQL().getFirst().getSQL();
    }

    private void applyJdbcControlBatch(final List<Long> ids, final LockOwner owner) {
        jdbcTemplate.batchUpdate(jdbcControlSql(ids.getFirst(), owner), ids, ids.size(), (statement, id) -> {
            statement.setLong(1, id);
            statement.setLong(2, 1L);
            statement.setString(3, owner.name());
            statement.setObject(4, AUDIT_TIME);
            statement.setObject(5, COB_DAY);
        });
    }

    private void assertConstraintError(final DataIntegrityViolationException failure, final String postgresState, final int mysqlCode) {
        final boolean postgres = queryFactory.getConfiguration().getTemplates() instanceof PostgreSQLTemplates;
        assertThat(failure.getCause()).isInstanceOfSatisfying(SQLException.class, cause -> assertThat(
                StreamSupport.stream(cause.spliterator(), false).filter(SQLException.class::isInstance).map(SQLException.class::cast))
                .anySatisfy(error -> {
                    assertThat(error.getSQLState()).isEqualTo(postgres ? postgresState : "23000");
                    if (!postgres) {
                        assertThat(error.getErrorCode()).isEqualTo(mysqlCode);
                    }
                }));
    }

    private TransactionTemplate transaction() {
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return transaction;
    }

    private List<Long> committedIds() {
        return transaction().execute(status -> lockIds());
    }

    private List<Long> lockIds() {
        return queryFactory.select(mLoanAccountLocks.loanId).from(mLoanAccountLocks).where(mLoanAccountLocks.loanId.in(IDS))
                .orderBy(mLoanAccountLocks.loanId.asc()).fetch();
    }

    private void assertControls() {
        transaction().executeWithoutResult(status -> {
            assertThat(queryFactory.select(mLoanAccountLocks.version).from(mLoanAccountLocks)
                    .where(mLoanAccountLocks.loanId.eq(CONTROL), mLoanAccountLocks.lockOwner.eq(LOAN_INLINE_COB_PROCESSING.name()))
                    .fetchOne()).isEqualTo(7L);
            assertThat(queryFactory.select(mWcLoanAccountLocks.version).from(mWcLoanAccountLocks)
                    .where(mWcLoanAccountLocks.loanId.eq(FIRST), mWcLoanAccountLocks.lockOwner.eq(LOAN_INLINE_COB_PROCESSING.name()))
                    .fetchOne()).isEqualTo(9L);
        });
    }
}
