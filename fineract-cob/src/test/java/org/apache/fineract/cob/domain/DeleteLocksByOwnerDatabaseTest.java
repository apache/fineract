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
package org.apache.fineract.cob.domain;

import static org.apache.fineract.cob.domain.LockOwner.LOAN_COB_CHUNK_PROCESSING;
import static org.apache.fineract.cob.domain.LockOwner.LOAN_INLINE_COB_PROCESSING;
import static org.apache.fineract.cob.domain.LockOwner.SAVINGS_COB_CHUNK_PROCESSING;
import static org.apache.fineract.cob.domain.LockOwner.SAVINGS_INLINE_COB_PROCESSING;
import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMLoanAccountLocks.mLoanAccountLocks;
import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;
import static org.apache.fineract.query.QMSavingsAccountLocks.mSavingsAccountLocks;
import static org.apache.fineract.query.QMWcLoanAccountLocks.mWcLoanAccountLocks;
import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.core.types.dsl.DateTimePath;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLBaseListener;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLListenerContext;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(LockingConfiguration.class)
class DeleteLocksByOwnerDatabaseTest extends QuerydslDatabaseTest {

    private static final long FIRST_ID = 201L;
    private static final long SECOND_ID = 202L;
    private static final long INLINE_ID = 203L;
    private static final long OUTSIDE_ID = 204L;
    private static final long MISSING_ID = 205L;
    private static final List<Long> FIXTURE_IDS = List.of(FIRST_ID, SECOND_ID, INLINE_ID, OUTSIDE_ID);
    private static final List<Long> REQUESTED_IDS = List.of(FIRST_ID, INLINE_ID, SECOND_ID, MISSING_ID, FIRST_ID);
    private static final Timestamp PLACED_ON = Timestamp.valueOf("2025-06-15 12:00:00");

    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final Map<String, LockingService> lockingServices;

    @BeforeEach
    void insertFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (final Long id : FIXTURE_IDS) {
                insertLoan(id);
                insertSavingsAccount(id);
            }
            for (final LockTable target : lockTables()) {
                for (final Long id : FIXTURE_IDS) {
                    final LockOwner owner = id == INLINE_ID ? target.inlineOwner() : target.chunkOwner();
                    queryFactory.insert(target.table()).set(target.id(), id).set(target.owner(), owner.name()).set(target.version(), 1L)
                            .set(target.placedOn(), PLACED_ON).execute();
                }
            }
        });
    }

    @AfterEach
    void deleteFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (final LockTable target : lockTables()) {
                queryFactory.delete(target.table()).where(target.id().in(FIXTURE_IDS)).execute();
            }
            queryFactory.delete(mLoan).where(mLoan.id.in(FIXTURE_IDS)).execute();
            queryFactory.delete(mSavingsAccount).where(mSavingsAccount.id.in(FIXTURE_IDS)).execute();
        });
    }

    @ParameterizedTest
    @MethodSource("lockTables")
    void commitsOnlyLocksMatchingRequestedIdsAndOwner(final LockTable target) {
        final LockingService service = lockingServices.get(target.serviceName());
        service.deleteByLoanIdInAndLockOwner(List.of(), target.chunkOwner());

        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            service.deleteByLoanIdInAndLockOwner(List.of(INLINE_ID, MISSING_ID), target.chunkOwner());
            assertThat(remainingIds(target)).containsExactlyInAnyOrderElementsOf(FIXTURE_IDS);
            service.deleteByLoanIdInAndLockOwner(REQUESTED_IDS, target.chunkOwner());
        });

        transaction.executeWithoutResult(status -> {
            assertThat(remainingIds(target)).containsExactlyInAnyOrder(INLINE_ID, OUTSIDE_ID);
            for (final LockTable other : lockTables()) {
                if (!other.serviceName().equals(target.serviceName())) {
                    assertThat(remainingIds(other)).containsExactlyInAnyOrderElementsOf(FIXTURE_IDS);
                }
            }
            service.deleteByLoanIdInAndLockOwner(REQUESTED_IDS, target.chunkOwner());
            assertThat(remainingIds(target)).containsExactlyInAnyOrder(INLINE_ID, OUTSIDE_ID);
            service.deleteByLoanIdInAndLockOwner(List.of(INLINE_ID), target.inlineOwner());
        });

        transaction.executeWithoutResult(status -> assertThat(remainingIds(target)).containsExactly(OUTSIDE_ID));
    }

    @ParameterizedTest
    @MethodSource("lockTables")
    void rollsBackDeletionAndUsesRequestedOwnerForTheSameIds(final LockTable target) {
        final LockingService service = lockingServices.get(target.serviceName());
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            service.deleteByLoanIdInAndLockOwner(REQUESTED_IDS, target.chunkOwner());
            assertThat(remainingIds(target)).containsExactlyInAnyOrder(INLINE_ID, OUTSIDE_ID);
            status.setRollbackOnly();
        });

        transaction.executeWithoutResult(status -> {
            assertThat(remainingIds(target)).containsExactlyInAnyOrderElementsOf(FIXTURE_IDS);
            service.deleteByLoanIdInAndLockOwner(REQUESTED_IDS, target.inlineOwner());
        });

        transaction.executeWithoutResult(
                status -> assertThat(remainingIds(target)).containsExactlyInAnyOrder(FIRST_ID, SECOND_ID, OUTSIDE_ID));
    }

    @ParameterizedTest
    @MethodSource("lockTables")
    void rendersParameterizedDeleteAndSkipsEmptyInput(final LockTable target) {
        final List<SQLBindings> deletes = new ArrayList<>();
        final SQLBaseListener listener = new SQLBaseListener() {

            @Override
            public void executed(final SQLListenerContext context) {
                deletes.add(context.getSQLBindings());
            }
        };
        final LockingService service = lockingServices.get(target.serviceName());
        final List<Long> singleId = List.of(MISSING_ID);
        final List<Long> multipleIds = List.of(MISSING_ID, MISSING_ID + 1);
        queryFactory.getConfiguration().addListener(listener);
        try {
            service.deleteByLoanIdInAndLockOwner(List.of(), target.chunkOwner());
            assertThat(deletes).isEmpty();
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                service.deleteByLoanIdInAndLockOwner(singleId, target.chunkOwner());
                service.deleteByLoanIdInAndLockOwner(multipleIds, target.chunkOwner());
            });
        } finally {
            queryFactory.getConfiguration().getListeners().getListeners().remove(listener);
        }

        assertThat(deletes).hasSize(2);
        final SQLBindings single = deletes.getFirst();
        final SQLBindings multiple = deletes.getLast();
        final String idColumn = target.table().getMetadata(target.id()).getName();
        final List<Object> singleBindings = single.getNullFriendlyBindings();
        final List<Object> multipleBindings = multiple.getNullFriendlyBindings();
        final String singleSql = normalizedDelete(single, target);
        final String multipleSql = normalizedDelete(multiple, target);
        if (queryFactory.getConfiguration().getTemplates() instanceof PostgreSQLTemplates) {
            assertThat(singleSql).isEqualTo(multipleSql).contains(idColumn + " = any (?)");
            assertThat(singleBindings).hasSize(2);
            assertThat(multipleBindings).hasSize(2);
            assertThat((Long[]) singleBindings.getFirst()).containsExactlyElementsOf(singleId);
            assertThat((Long[]) multipleBindings.getFirst()).containsExactlyElementsOf(multipleIds);
            assertThat(singleBindings.getLast()).isEqualTo(target.chunkOwner().name());
            assertThat(multipleBindings.getLast()).isEqualTo(target.chunkOwner().name());
        } else {
            assertThat(singleSql).contains(idColumn + " in (?)");
            assertThat(multipleSql).contains(idColumn + " in (?,?)");
            assertThat(singleBindings).containsExactly(singleId.getFirst(), target.chunkOwner().name());
            assertThat(multipleBindings).containsExactly(multipleIds.getFirst(), multipleIds.getLast(), target.chunkOwner().name());
        }
    }

    private String normalizedDelete(final SQLBindings bindings, final LockTable target) {
        final String sql = bindings.getSQL().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replace(", ", ",").trim();
        assertThat(sql).startsWith("delete from " + target.table().getTableName() + " ").contains("lock_owner = ?");
        return sql;
    }

    private List<Long> remainingIds(final LockTable target) {
        return queryFactory.select(target.id()).from(target.table()).where(target.id().in(FIXTURE_IDS)).fetch();
    }

    private static List<LockTable> lockTables() {
        return List.of(
                new LockTable("loanLocks", mLoanAccountLocks, mLoanAccountLocks.loanId, mLoanAccountLocks.lockOwner,
                        mLoanAccountLocks.version, mLoanAccountLocks.lockPlacedOn, LOAN_COB_CHUNK_PROCESSING, LOAN_INLINE_COB_PROCESSING),
                new LockTable("workingCapitalLoanLocks", mWcLoanAccountLocks, mWcLoanAccountLocks.loanId, mWcLoanAccountLocks.lockOwner,
                        mWcLoanAccountLocks.version, mWcLoanAccountLocks.lockPlacedOn, LOAN_COB_CHUNK_PROCESSING,
                        LOAN_INLINE_COB_PROCESSING),
                new LockTable("savingsLocks", mSavingsAccountLocks, mSavingsAccountLocks.savingsId, mSavingsAccountLocks.lockOwner,
                        mSavingsAccountLocks.version, mSavingsAccountLocks.lockPlacedOn, SAVINGS_COB_CHUNK_PROCESSING,
                        SAVINGS_INLINE_COB_PROCESSING));
    }

    private record LockTable(String serviceName, RelationalPath<?> table, NumberPath<Long> id, StringPath owner, NumberPath<Long> version,
            DateTimePath<Timestamp> placedOn, LockOwner chunkOwner, LockOwner inlineOwner) {
    }

    private void insertLoan(final long id) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "delete-lock-test-" + id).set(mLoan.loanStatusId, 300)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 1)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, PLACED_ON)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, PLACED_ON).execute();
    }

    private void insertSavingsAccount(final long id) {
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, id).set(mSavingsAccount.accountNo, "delete-lock-test-" + id)
                .set(mSavingsAccount.currencyCode, "USD").set(mSavingsAccount.currencyDigits, 2)
                .set(mSavingsAccount.submittedonDate, Date.valueOf("2025-06-15"))
                .set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO).set(mSavingsAccount.interestCompoundingPeriodEnum, 1)
                .set(mSavingsAccount.interestCalculationTypeEnum, 1).set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365)
                .set(mSavingsAccount.createdBy, 1L).set(mSavingsAccount.createdOnUtc, PLACED_ON).set(mSavingsAccount.lastModifiedBy, 1L)
                .set(mSavingsAccount.lastModifiedOnUtc, PLACED_ON).execute();
    }
}
