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
package org.apache.fineract.portfolio.account.service;

import static org.apache.fineract.query.QMAccountTransferDetails.mAccountTransferDetails;
import static org.apache.fineract.query.QMAccountTransferTransaction.mAccountTransferTransaction;
import static org.apache.fineract.query.QMOffice.mOffice;
import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;
import static org.apache.fineract.query.QMSavingsAccountTransaction.mSavingsAccountTransaction;
import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.SQLQueryFactory;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.persistence.ExtendedDataSourceTransactionManager;
import org.apache.fineract.infrastructure.core.persistence.ExtendedJpaTransactionManager;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.organisation.office.service.OfficeReadPlatformService;
import org.apache.fineract.portfolio.account.mapper.AccountTransfersMapper;
import org.apache.fineract.portfolio.client.service.ClientReadPlatformService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.EclipseLinkJpaVendorAdapter;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ AccountTransfersReadPlatformServiceImpl.class, AccountTransfersMapper.class,
        PostInterestTransactionIdsWithPivotDateDatabaseTest.TransactionConfig.class })
@MockitoBean(types = { ClientReadPlatformService.class, OfficeReadPlatformService.class, PortfolioAccountReadPlatformService.class,
        ColumnValidator.class, DatabaseSpecificSQLGenerator.class, PaginationHelper.class, SqlValidator.class })
class PostInterestTransactionIdsWithPivotDateDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate DATE = LocalDate.of(2026, 4, 3);
    private static final Timestamp CREATED = Timestamp.valueOf(DATE.atStartOfDay());
    private static final long OFFICE = 9401L;
    private static final long ACCOUNT = 9411L;
    private static final long OTHER_ACCOUNT = 9412L;
    private static final int INTEREST_TRANSFER = 4;
    private static final long OTHER_TRANSFER = 9445L;

    private final AccountTransfersReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final ExtendedDataSourceTransactionManager jdbcTransactionManager;
    private final ExtendedJpaTransactionManager jpaTransactionManager;
    private final EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void createTransfers() {
        new TransactionTemplate(jdbcTransactionManager).executeWithoutResult(status -> {
            queryFactory.insert(mOffice).set(mOffice.id, OFFICE).set(mOffice.name, "Pivot transfers")
                    .set(mOffice.openingDate, Date.valueOf(DATE)).execute();
            insertSavings(ACCOUNT);
            insertSavings(OTHER_ACCOUNT);
            insertTransaction(9421L, ACCOUNT);
            insertTransaction(9422L, ACCOUNT);
            insertTransaction(9423L, OTHER_ACCOUNT);
            insertTransaction(9424L, ACCOUNT);

            insertDetails(9431L, ACCOUNT, OTHER_ACCOUNT, INTEREST_TRANSFER);
            insertDetails(9432L, ACCOUNT, OTHER_ACCOUNT, INTEREST_TRANSFER);
            insertDetails(9433L, OTHER_ACCOUNT, ACCOUNT, INTEREST_TRANSFER);
            insertDetails(9434L, ACCOUNT, OTHER_ACCOUNT, 1);
            insertDetails(9435L, ACCOUNT, OTHER_ACCOUNT, null);
            insertDetails(9436L, null, ACCOUNT, INTEREST_TRANSFER);

            insertTransfer(9441L, 9431L, 9421L, DATE, false);
            insertTransfer(9442L, 9431L, 9421L, DATE.plusDays(1), false);
            insertTransfer(9443L, 9432L, 9422L, DATE.plusDays(1), false);
            insertTransfer(9450L, 9432L, 9424L, DATE.minusDays(1), false);
            insertTransfer(9444L, 9432L, null, DATE, false);
            insertTransfer(OTHER_TRANSFER, 9433L, 9423L, DATE, false);
            insertTransfer(9446L, 9431L, 9422L, DATE, true);
            insertTransfer(9447L, 9434L, 9422L, DATE, false);
            insertTransfer(9448L, 9435L, 9422L, DATE, false);
            insertTransfer(9449L, 9436L, null, DATE, false);
        });
    }

    @AfterEach
    void removeTransfers() {
        new TransactionTemplate(jdbcTransactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mAccountTransferTransaction)
                    .where(mAccountTransferTransaction.accountTransferDetailsId.between(9431L, 9436L)).execute();
            queryFactory.delete(mAccountTransferDetails).where(mAccountTransferDetails.fromOfficeId.eq(OFFICE)).execute();
            queryFactory.delete(mSavingsAccountTransaction).where(mSavingsAccountTransaction.officeId.eq(OFFICE)).execute();
            queryFactory.delete(mSavingsAccount).where(mSavingsAccount.id.in(ACCOUNT, OTHER_ACCOUNT)).execute();
            queryFactory.delete(mOffice).where(mOffice.id.eq(OFFICE)).execute();
        });
    }

    @Test
    void returnsUnreversedInterestTransfersOnOrAfterThePivotAcrossDetails() {
        assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(ACCOUNT, DATE)).containsExactlyInAnyOrder(9421L, 9421L, 9422L,
                null);
    }

    @Test
    void filtersByTransferDateEvenWhenTheSavingsTransactionIsEarlier() {
        assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(ACCOUNT, DATE.plusDays(1))).containsExactlyInAnyOrder(9421L, 9422L);
    }

    @Test
    @ResourceLock(Resources.TIME_ZONE)
    void includesThePivotDayEvenWhenTheJvmTimeZoneSkippedIt() {
        final LocalDate pivot = LocalDate.of(2011, 12, 30);
        new TransactionTemplate(jdbcTransactionManager).executeWithoutResult(status -> {
            queryFactory.update(mAccountTransferTransaction)
                    .set(mAccountTransferTransaction.transactionDate,
                            Expressions.dateTemplate(Date.class, "{0}", Expressions.constant(pivot)))
                    .where(mAccountTransferTransaction.id.eq(OTHER_TRANSFER)).execute();
            assertThat(queryFactory.select(mAccountTransferTransaction.transactionDate.stringValue()).from(mAccountTransferTransaction)
                    .where(mAccountTransferTransaction.id.eq(OTHER_TRANSFER)).fetchOne()).isEqualTo(pivot.toString());
        });

        final TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Apia"));
            assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(OTHER_ACCOUNT, pivot)).containsExactly(9423L);
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    void returnsNoTransfersAfterTheLastTransferDate() {
        assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(ACCOUNT, DATE.plusDays(2))).isEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 9499L)
    void returnsNoTransfersForAnUnknownOrNullSourceAccount(final Long accountId) {
        assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(accountId, DATE)).isEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = ACCOUNT)
    void returnsNoTransfersForANullPivotDate(final Long accountId) {
        assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(accountId, null)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void observesTransferDateChangesInTheCallerTransaction(final boolean rollback) {
        final TransactionTemplate transaction = new TransactionTemplate(jdbcTransactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_UNCOMMITTED);
        transaction.executeWithoutResult(status -> {
            queryFactory.update(mAccountTransferTransaction)
                    .set(mAccountTransferTransaction.transactionDate, Date.valueOf(DATE.minusDays(1)))
                    .where(mAccountTransferTransaction.id.eq(OTHER_TRANSFER)).execute();
            assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(OTHER_ACCOUNT, DATE)).isEmpty();
            if (rollback) {
                status.setRollbackOnly();
            }
        });
        if (rollback) {
            assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(OTHER_ACCOUNT, DATE)).containsExactly(9423L);
        } else {
            assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(OTHER_ACCOUNT, DATE)).isEmpty();
        }
    }

    @Test
    void seesFlushedJpaReversalWithoutCommittingIt() {
        new TransactionTemplate(jpaTransactionManager).executeWithoutResult(status -> {
            final EntityManager entityManager = Objects
                    .requireNonNull(EntityManagerFactoryUtils.getTransactionalEntityManager(entityManagerFactory));
            entityManager.find(TransferReversal.class, OTHER_TRANSFER).reversed = true;
            entityManager.flush();
            assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(OTHER_ACCOUNT, DATE)).isEmpty();
            status.setRollbackOnly();
        });
        assertThat(service.fetchPostInterestTransactionIdsWithPivotDate(OTHER_ACCOUNT, DATE)).containsExactly(9423L);
    }

    private void insertSavings(final long id) {
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, id).set(mSavingsAccount.accountNo, "pivot-" + id)
                .set(mSavingsAccount.currencyCode, "USD").set(mSavingsAccount.currencyDigits, 2)
                .set(mSavingsAccount.submittedonDate, Date.valueOf(DATE)).set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO)
                .set(mSavingsAccount.interestCompoundingPeriodEnum, 1).set(mSavingsAccount.interestCalculationTypeEnum, 1)
                .set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365).set(mSavingsAccount.createdBy, 1L)
                .set(mSavingsAccount.createdOnUtc, CREATED).set(mSavingsAccount.lastModifiedBy, 1L)
                .set(mSavingsAccount.lastModifiedOnUtc, CREATED).execute();
    }

    private void insertTransaction(final long id, final long accountId) {
        queryFactory.insert(mSavingsAccountTransaction).set(mSavingsAccountTransaction.id, id)
                .set(mSavingsAccountTransaction.savingsAccountId, accountId).set(mSavingsAccountTransaction.officeId, OFFICE)
                .set(mSavingsAccountTransaction.transactionTypeEnum, 3).set(mSavingsAccountTransaction.isReversed, false)
                .set(mSavingsAccountTransaction.transactionDate, Date.valueOf(DATE)).set(mSavingsAccountTransaction.amount, BigDecimal.TEN)
                .set(mSavingsAccountTransaction.submittedOnDate, Date.valueOf(DATE)).set(mSavingsAccountTransaction.createdBy, 1L)
                .set(mSavingsAccountTransaction.createdOnUtc, CREATED).set(mSavingsAccountTransaction.lastModifiedBy, 1L)
                .set(mSavingsAccountTransaction.lastModifiedOnUtc, CREATED).execute();
    }

    private void insertDetails(final long id, final Long source, final long destination, final Integer type) {
        queryFactory.insert(mAccountTransferDetails).set(mAccountTransferDetails.id, id).set(mAccountTransferDetails.fromOfficeId, OFFICE)
                .set(mAccountTransferDetails.toOfficeId, OFFICE).set(mAccountTransferDetails.fromSavingsAccountId, source)
                .set(mAccountTransferDetails.toSavingsAccountId, destination).set(mAccountTransferDetails.transferType, type).execute();
    }

    private void insertTransfer(final long id, final long detailsId, final Long sourceId, final LocalDate date, final boolean reversed) {
        queryFactory.insert(mAccountTransferTransaction).set(mAccountTransferTransaction.id, id)
                .set(mAccountTransferTransaction.accountTransferDetailsId, detailsId)
                .set(mAccountTransferTransaction.fromSavingsTransactionId, sourceId)
                .set(mAccountTransferTransaction.transactionDate, Date.valueOf(date)).set(mAccountTransferTransaction.currencyCode, "USD")
                .set(mAccountTransferTransaction.currencyDigits, 2).set(mAccountTransferTransaction.amount, BigDecimal.TEN)
                .set(mAccountTransferTransaction.description, "Transfer " + id).set(mAccountTransferTransaction.isReversed, reversed)
                .execute();
    }

    @Entity
    @Table(name = "m_account_transfer_transaction")
    public static class TransferReversal {

        @Id
        private Long id;

        @Column(name = "is_reversed")
        private boolean reversed;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TransactionConfig {

        @Bean
        ExtendedDataSourceTransactionManager jdbcTransactionManager(final DataSource dataSource) {
            final ExtendedDataSourceTransactionManager manager = new ExtendedDataSourceTransactionManager(false);
            manager.setDataSource(dataSource);
            manager.setValidateExistingTransaction(true);
            return manager;
        }

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(final DataSource dataSource) {
            final LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
            factory.setPersistenceUnitName("pivot-interest-transfers");
            factory.setDataSource(dataSource);
            factory.setManagedTypes(PersistenceManagedTypes.of(TransferReversal.class.getName()));
            factory.setJpaVendorAdapter(new EclipseLinkJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of("eclipselink.weaving", "false"));
            return factory;
        }

        @Bean
        @Primary
        ExtendedJpaTransactionManager transactionManager(final EntityManagerFactory entityManagerFactory) {
            final ExtendedJpaTransactionManager manager = new ExtendedJpaTransactionManager(false);
            manager.setEntityManagerFactory(entityManagerFactory);
            manager.setValidateExistingTransaction(true);
            return manager;
        }
    }
}
