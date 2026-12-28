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

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.DateTimePath;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLBaseListener;
import com.querydsl.sql.SQLListenerContext;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.spring.SpringConnectionProvider;
import com.querydsl.sql.spring.SpringExceptionTranslator;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(LockingConfiguration.class)
@TestPropertySource(properties = "fineract.query.in-clause-parameter-size-limit=2")
class UpgradeLockDatabaseTest extends QuerydslDatabaseTest {

    private static final long FIRST_ID = 301L;
    private static final long SECOND_ID = 302L;
    private static final long THIRD_ID = 303L;
    private static final long OUTSIDE_ID = 304L;
    private static final List<Long> FIXTURE_IDS = List.of(FIRST_ID, SECOND_ID, THIRD_ID, OUTSIDE_ID);
    private static final List<Long> TARGET_IDS = List.of(FIRST_ID, SECOND_ID, THIRD_ID);
    private static final Timestamp INITIAL_PLACED_ON = Timestamp.from(Instant.parse("2025-06-15T12:00:00Z"));

    private final DatabaseSpecificSQLGenerator sqlGenerator;
    private final FineractProperties fineractProperties;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private final Environment environment;

    @BeforeEach
    void insertFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (final Long id : FIXTURE_IDS) {
                insertLoan(id);
                insertSavingsAccount(id);
            }
            for (final LockTable target : lockTables()) {
                for (final Long id : FIXTURE_IDS) {
                    queryFactory.insert(target.table()).set(target.id(), id).set(target.owner(), target.initialOwner().name())
                            .set(target.version(), 1L).set(target.placedOn(), INITIAL_PLACED_ON).execute();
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
    void upgradesMatchingLocksInChunksAndPreservesUtcInstant(final LockTable target) {
        final AtomicInteger executedBatches = new AtomicInteger();
        final SQLBaseListener listener = new SQLBaseListener() {

            @Override
            public void executed(final SQLListenerContext context) {
                executedBatches.incrementAndGet();
            }
        };

        final TimeZone originalTimeZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
        try {
            final DriverManagerDataSource nonUtcDataSource = new DriverManagerDataSource(
                    environment.getRequiredProperty("spring.datasource.url"), environment.getRequiredProperty("spring.datasource.username"),
                    environment.getRequiredProperty("spring.datasource.password"));
            final PlatformTransactionManager nonUtcTransactionManager = new DataSourceTransactionManager(nonUtcDataSource);
            final Configuration nonUtcConfiguration = new Configuration(queryFactory.getConfiguration().getTemplates());
            nonUtcConfiguration.setExceptionTranslator(new SpringExceptionTranslator());
            final SQLQueryFactory nonUtcQueryFactory = new SQLQueryFactory(nonUtcConfiguration,
                    new SpringConnectionProvider(nonUtcDataSource));
            final LockingService service = new DatabaseLockingService(new JdbcTemplate(nonUtcDataSource), sqlGenerator, fineractProperties,
                    nonUtcQueryFactory, target.table(), target.id(), target.owner(), target.version(), target.placedOn());

            final Instant beforeUpgrade;
            final Instant afterUpgrade;
            nonUtcConfiguration.addListener(listener);
            try {
                service.upgradeLock(List.of(), target.upgradedOwner());
                assertThat(executedBatches.get()).isZero();

                beforeUpgrade = Instant.now().truncatedTo(ChronoUnit.SECONDS);
                new TransactionTemplate(nonUtcTransactionManager)
                        .executeWithoutResult(status -> service.upgradeLock(TARGET_IDS, target.upgradedOwner()));
                afterUpgrade = Instant.now().plusSeconds(1);
            } finally {
                nonUtcConfiguration.getListeners().getListeners().remove(listener);
            }

            assertThat(executedBatches.get()).isEqualTo(2);

            for (final Long id : TARGET_IDS) {
                final Tuple row = fetchLockRow(nonUtcTransactionManager, nonUtcQueryFactory, target, id);
                assertThat(row).isNotNull();
                assertThat(row.get(target.version())).isEqualTo(2L);
                assertThat(row.get(target.owner())).isEqualTo(target.upgradedOwner().name());
                final Timestamp upgradedPlacedOn = row.get(target.placedOn());
                assertThat(upgradedPlacedOn).isNotNull();
                assertThat(upgradedPlacedOn.toInstant()).isBetween(beforeUpgrade, afterUpgrade);
            }
        } finally {
            TimeZone.setDefault(originalTimeZone);
        }

        final Tuple untouchedRow = fetchLockRow(transactionManager, queryFactory, target, OUTSIDE_ID);
        assertThat(untouchedRow).isNotNull();
        assertThat(untouchedRow.get(target.version())).isEqualTo(1L);
        assertThat(untouchedRow.get(target.owner())).isEqualTo(target.initialOwner().name());
        assertThat(untouchedRow.get(target.placedOn()).toInstant()).isEqualTo(INITIAL_PLACED_ON.toInstant());
    }

    private Tuple fetchLockRow(final PlatformTransactionManager txManager, final SQLQueryFactory factory, final LockTable target,
            final long id) {
        return new TransactionTemplate(txManager).execute(status -> factory.select(target.version(), target.owner(), target.placedOn())
                .from(target.table()).where(target.id().eq(id)).fetchOne());
    }

    private static List<LockTable> lockTables() {
        return List.of(
                new LockTable(mLoanAccountLocks, mLoanAccountLocks.loanId, mLoanAccountLocks.lockOwner, mLoanAccountLocks.version,
                        mLoanAccountLocks.lockPlacedOn, LOAN_COB_CHUNK_PROCESSING, LOAN_INLINE_COB_PROCESSING),
                new LockTable(mWcLoanAccountLocks, mWcLoanAccountLocks.loanId, mWcLoanAccountLocks.lockOwner, mWcLoanAccountLocks.version,
                        mWcLoanAccountLocks.lockPlacedOn, LOAN_COB_CHUNK_PROCESSING, LOAN_INLINE_COB_PROCESSING),
                new LockTable(mSavingsAccountLocks, mSavingsAccountLocks.savingsId, mSavingsAccountLocks.lockOwner,
                        mSavingsAccountLocks.version, mSavingsAccountLocks.lockPlacedOn, SAVINGS_COB_CHUNK_PROCESSING,
                        SAVINGS_INLINE_COB_PROCESSING));
    }

    private record LockTable(RelationalPath<?> table, NumberPath<Long> id, StringPath owner, NumberPath<Long> version,
            DateTimePath<Timestamp> placedOn, LockOwner initialOwner, LockOwner upgradedOwner) {
    }

    private void insertLoan(final long id) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "upg-lock-" + id).set(mLoan.loanStatusId, 300)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 1)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, INITIAL_PLACED_ON)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, INITIAL_PLACED_ON).execute();
    }

    private void insertSavingsAccount(final long id) {
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, id).set(mSavingsAccount.accountNo, "upg-lock-" + id)
                .set(mSavingsAccount.currencyCode, "USD").set(mSavingsAccount.currencyDigits, 2)
                .set(mSavingsAccount.submittedonDate, Date.valueOf("2025-06-15"))
                .set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO).set(mSavingsAccount.interestCompoundingPeriodEnum, 1)
                .set(mSavingsAccount.interestCalculationTypeEnum, 1).set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365)
                .set(mSavingsAccount.createdBy, 1L).set(mSavingsAccount.createdOnUtc, INITIAL_PLACED_ON)
                .set(mSavingsAccount.lastModifiedBy, 1L).set(mSavingsAccount.lastModifiedOnUtc, INITIAL_PLACED_ON).execute();
    }
}
