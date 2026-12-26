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
package org.apache.fineract.portfolio.shareaccounts.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.accounting.common.AccountingRuleType;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.EclipseLinkJpaDialect;
import org.springframework.orm.jpa.vendor.EclipseLinkJpaVendorAdapter;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Regression test for FINERACT-3645: of two transactions that read the same share account or share product, only the
 * first one can write it. The other one fails with a {@link ConcurrencyFailureException}, which the command retry
 * handles by running the command again on the new data.
 */
@Testcontainers(disabledWithoutDocker = true)
class ShareOptimisticLockingTest {

    private static final LocalDate DATE = LocalDate.of(2025, 1, 1);
    private static final long SHARES = 100L;

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private static HikariDataSource dataSource;
    private static LocalContainerEntityManagerFactoryBean factory;
    private static EntityManager entityManager;
    private static TransactionTemplate newTransaction;

    private Long accountId;
    private Long productId;

    @BeforeAll
    static void createSchema() {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());

        factory = new LocalContainerEntityManagerFactoryBean();
        factory.setPersistenceUnitName("share-optimistic-locking");
        factory.setDataSource(dataSource);
        // the share entities reach most of the other entities
        factory.setPackagesToScan("org.apache.fineract");
        factory.setJpaVendorAdapter(new EclipseLinkJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("eclipselink.weaving", "false", "eclipselink.cache.shared.default", "false",
                "eclipselink.ddl-generation", "create-tables", "eclipselink.logging.level", "OFF"));
        factory.afterPropertiesSet();

        final JpaTransactionManager transactionManager = new JpaTransactionManager(factory.getObject());
        transactionManager.setJpaDialect(new EclipseLinkJpaDialect());
        newTransaction = new TransactionTemplate(transactionManager);
        newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        entityManager = SharedEntityManagerCreator.createSharedEntityManager(factory.getObject());
    }

    @AfterAll
    static void close() {
        factory.destroy();
        dataSource.close();
    }

    @BeforeEach
    void createApprovedAccount() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
        newTransaction.executeWithoutResult(status -> {
            final String name = Long.toString(System.nanoTime());
            final ShareProduct product = new ShareProduct(name, name, "Shares", null, new MonetaryCurrency("USD", 2, 0), SHARES, SHARES,
                    BigDecimal.TEN, BigDecimal.valueOf(1000), 1L, 1L, SHARES, new HashSet<>(), new HashSet<>(), true, null, null, null,
                    null, AccountingRuleType.NONE);
            entityManager.persist(product);
            final ShareAccountTransaction purchase = new ShareAccountTransaction(DATE, SHARES, BigDecimal.TEN);
            final ShareAccount account = new ShareAccount(null, product, null, product.getCurrency(), null, name, null, SHARES,
                    new HashSet<>(Set.of(purchase)), true, null, null, null, null, new HashSet<>(), null, DATE, null, null, null, null,
                    null, null, null, null, null, null);
            purchase.setShareAccount(account);
            account.approve(DATE, null);
            entityManager.persist(account);
            entityManager.flush();
            productId = product.getId();
            accountId = account.getId();
        });
    }

    @AfterEach
    void resetContext() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aSecondApprovalCannotOverwriteTheSubscribedSharesOfTheFirst() {
        assertThrows(ConcurrencyFailureException.class, () -> newTransaction.executeWithoutResult(second -> {
            final ShareProduct readBySecond = product();
            newTransaction.executeWithoutResult(first -> product().addSubscribedShares(60L));
            readBySecond.addSubscribedShares(70L);
        }));

        newTransaction.executeWithoutResult(status -> assertEquals(60L, product().getSubscribedShares()));
    }

    @Test
    void aSecondRedemptionCannotRedeemTheSharesOfTheFirst() {
        assertThrows(ConcurrencyFailureException.class, () -> newTransaction.executeWithoutResult(second -> {
            final ShareAccount readBySecond = account();
            newTransaction.executeWithoutResult(first -> redeemAll(account()));
            redeemAll(readBySecond);
        }));

        newTransaction.executeWithoutResult(status -> {
            assertEquals(0L, account().getTotalApprovedShares());
            assertEquals(1, account().getShareAccountTransactions().stream().filter(ShareAccountTransaction::isRedeemTransaction).count());
        });
    }

    private static void redeemAll(final ShareAccount account) {
        account.addAdditionalPurchasedShares(ShareAccountTransaction.createRedeemTransaction(DATE, SHARES, BigDecimal.TEN));
    }

    private ShareProduct product() {
        return entityManager.find(ShareProduct.class, productId);
    }

    private ShareAccount account() {
        return entityManager.find(ShareAccount.class, accountId);
    }
}
