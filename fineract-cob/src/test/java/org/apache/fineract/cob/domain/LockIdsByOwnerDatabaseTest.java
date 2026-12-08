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
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(LockingConfiguration.class)
class LockIdsByOwnerDatabaseTest extends QuerydslDatabaseTest {

    private static final long FIRST_ID = 101L;
    private static final long SECOND_ID = 102L;
    private static final long THIRD_ID = 103L;
    private static final long OUTSIDE_ID = 104L;
    private static final long UNLOCKED_ID = 105L;
    private static final List<Long> FIXTURE_IDS = List.of(FIRST_ID, SECOND_ID, THIRD_ID, OUTSIDE_ID, UNLOCKED_ID);
    private static final Timestamp PLACED_ON = Timestamp.valueOf("2025-06-15 12:00:00");

    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final Map<String, LockingService> lockingServices;

    @BeforeAll
    void insertFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (final Long id : FIXTURE_IDS) {
                insertLoan(id);
                insertSavingsAccount(id);
            }
            insertLocks(mLoanAccountLocks, mLoanAccountLocks.loanId, mLoanAccountLocks.lockOwner, mLoanAccountLocks.version,
                    mLoanAccountLocks.lockPlacedOn, LOAN_COB_CHUNK_PROCESSING, LOAN_INLINE_COB_PROCESSING, THIRD_ID);
            insertLocks(mWcLoanAccountLocks, mWcLoanAccountLocks.loanId, mWcLoanAccountLocks.lockOwner, mWcLoanAccountLocks.version,
                    mWcLoanAccountLocks.lockPlacedOn, LOAN_COB_CHUNK_PROCESSING, LOAN_INLINE_COB_PROCESSING, FIRST_ID);
            insertLocks(mSavingsAccountLocks, mSavingsAccountLocks.savingsId, mSavingsAccountLocks.lockOwner, mSavingsAccountLocks.version,
                    mSavingsAccountLocks.lockPlacedOn, SAVINGS_COB_CHUNK_PROCESSING, SAVINGS_INLINE_COB_PROCESSING, SECOND_ID);
        });
    }

    @AfterAll
    void deleteFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mLoanAccountLocks).where(mLoanAccountLocks.loanId.in(FIXTURE_IDS)).execute();
            queryFactory.delete(mWcLoanAccountLocks).where(mWcLoanAccountLocks.loanId.in(FIXTURE_IDS)).execute();
            queryFactory.delete(mSavingsAccountLocks).where(mSavingsAccountLocks.savingsId.in(FIXTURE_IDS)).execute();
            queryFactory.delete(mLoan).where(mLoan.id.in(FIXTURE_IDS)).execute();
            queryFactory.delete(mSavingsAccount).where(mSavingsAccount.id.in(FIXTURE_IDS)).execute();
        });
    }

    @Test
    void findsLoanLocksForTheRequestedOwner() {
        assertLookup("loanLocks", LOAN_COB_CHUNK_PROCESSING, LOAN_INLINE_COB_PROCESSING, FIRST_ID, SECOND_ID, THIRD_ID);
    }

    @Test
    void findsWorkingCapitalLoanLocksForTheRequestedOwner() {
        assertLookup("workingCapitalLoanLocks", LOAN_COB_CHUNK_PROCESSING, LOAN_INLINE_COB_PROCESSING, SECOND_ID, THIRD_ID, FIRST_ID);
    }

    @Test
    void findsSavingsLocksForTheRequestedOwner() {
        assertLookup("savingsLocks", SAVINGS_COB_CHUNK_PROCESSING, SAVINGS_INLINE_COB_PROCESSING, FIRST_ID, THIRD_ID, SECOND_ID);
    }

    private void assertLookup(final String service, final LockOwner chunkOwner, final LockOwner inlineOwner, final long firstMatch,
            final long secondMatch, final long inlineMatch) {
        final LockingService lockingService = lockingServices.get(service);
        final List<Long> requestedIds = List.of(FIRST_ID, SECOND_ID, THIRD_ID, UNLOCKED_ID, firstMatch);
        assertThat(lockingService.findLockIdsByLoanIdInAndLockOwner(requestedIds, chunkOwner)).containsExactlyInAnyOrder(firstMatch,
                secondMatch);
        assertThat(lockingService.findLockIdsByLoanIdInAndLockOwner(requestedIds, inlineOwner)).containsExactly(inlineMatch);
        assertThat(lockingService.findLockIdsByLoanIdInAndLockOwner(List.of(firstMatch), chunkOwner)).containsExactly(firstMatch);
        assertThat(lockingService.findLockIdsByLoanIdInAndLockOwner(List.of(inlineMatch, UNLOCKED_ID), chunkOwner)).isEmpty();
        assertThat(lockingService.findLockIdsByLoanIdInAndLockOwner(List.of(), chunkOwner)).isEmpty();
    }

    private void insertLocks(final RelationalPath<?> table, final NumberPath<Long> idPath, final StringPath ownerPath,
            final NumberPath<Long> version, final DateTimePath<Timestamp> placedOn, final LockOwner chunkOwner, final LockOwner inlineOwner,
            final long inlineId) {
        for (final Long id : List.of(FIRST_ID, SECOND_ID, THIRD_ID, OUTSIDE_ID)) {
            final LockOwner owner = id == inlineId ? inlineOwner : chunkOwner;
            queryFactory.insert(table).set(idPath, id).set(ownerPath, owner.name()).set(version, 1L).set(placedOn, PLACED_ON).execute();
        }
    }

    private void insertLoan(final long id) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "lock-test-" + id).set(mLoan.loanStatusId, 300)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 1)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, PLACED_ON)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, PLACED_ON).execute();
    }

    private void insertSavingsAccount(final long id) {
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, id).set(mSavingsAccount.accountNo, "lock-test-" + id)
                .set(mSavingsAccount.currencyCode, "USD").set(mSavingsAccount.currencyDigits, 2)
                .set(mSavingsAccount.submittedonDate, Date.valueOf("2025-06-15"))
                .set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO).set(mSavingsAccount.interestCompoundingPeriodEnum, 1)
                .set(mSavingsAccount.interestCalculationTypeEnum, 1).set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365)
                .set(mSavingsAccount.createdBy, 1L).set(mSavingsAccount.createdOnUtc, PLACED_ON).set(mSavingsAccount.lastModifiedBy, 1L)
                .set(mSavingsAccount.lastModifiedOnUtc, PLACED_ON).execute();
    }
}
