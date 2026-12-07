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
package org.apache.fineract.infrastructure.core.service.tenant;

import static java.util.Objects.requireNonNull;
import static org.apache.fineract.query.tenantstore.QTenantServerConnections.tenantServerConnections;
import static org.apache.fineract.query.tenantstore.QTenants.tenants;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.spring.SpringConnectionProvider;
import java.util.List;
import java.util.Locale;
import javax.sql.DataSource;
import liquibase.integration.spring.SpringLiquibase;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.InvalidTenantIdentifierException;
import org.apache.fineract.test.database.DatabaseContainerTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(classes = JdbcTenantDetailsServiceDatabaseTest.DatabaseConfiguration.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class JdbcTenantDetailsServiceDatabaseTest extends DatabaseContainerTest {

    private static final String IDENTIFIER = "sql030'fixture";
    private static final String CONTROL = "sql030-control";
    private static final long TENANT_ID = 307101L;
    private static final long CONTROL_ID = 307102L;
    private static final long OLTP_ID = 307103L;
    private static final long REPORT_ID = 307104L;
    private static final long SHARED_TENANT_ID = 307201L;
    private static final long UNUSED_CONNECTION_ID = 307202L;

    private final TenantDetailsService service;
    private final SQLQueryFactory queries;
    private final TransactionTemplate transaction;
    private final Cache tenantsById;

    JdbcTenantDetailsServiceDatabaseTest(final TenantDetailsService service, final CacheManager cacheManager,
            @Qualifier("hikariTenantDataSource") final DataSource store, @Value("${spring.datasource.platform}") final String platform) {
        this.service = service;
        this.tenantsById = requireNonNull(cacheManager.getCache("tenantsById"), "Missing tenantsById cache");
        this.transaction = new TransactionTemplate(new JdbcTransactionManager(store));
        final SQLTemplates templates = "postgresql".equals(platform) ? PostgreSQLTemplates.DEFAULT : MySQLTemplates.DEFAULT;
        this.queries = new SQLQueryFactory(templates, new SpringConnectionProvider(store));
    }

    @AfterEach
    void cleanUp() {
        ThreadLocalContextUtil.clearTenant();
        tenantsById.clear();
        transaction.executeWithoutResult(status -> {
            queries.delete(tenants).where(tenants.id.in(TENANT_ID, CONTROL_ID, SHARED_TENANT_ID)).execute();
            queries.delete(tenantServerConnections).where(tenantServerConnections.id.in(OLTP_ID, REPORT_ID, UNUSED_CONNECTION_ID))
                    .execute();
        });
    }

    @Test
    void selectsTheOltpConnectionByLiteralIdentifierOutsideATransaction() {
        transaction.executeWithoutResult(status -> insertFixtures());
        final FineractPlatformTenant expected = expectedTenant();
        assertThat(ThreadLocalContextUtil.getTenant()).isNull();
        final FineractPlatformTenant actual = service.loadTenantById(IDENTIFIER);
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
        assertThat(service.loadTenantById(IDENTIFIER)).isSameAs(actual);
        ThreadLocalContextUtil.setTenant(service.loadTenantById(CONTROL));
        tenantsById.evict(IDENTIFIER);
        assertThat(service.loadTenantById(IDENTIFIER)).usingRecursiveComparison().isEqualTo(expected);
        final String upperCaseIdentifier = IDENTIFIER.toUpperCase(Locale.ROOT);
        if (queries.getConfiguration().getTemplates() instanceof PostgreSQLTemplates) {
            assertMissing(upperCaseIdentifier);
        } else {
            assertThat(service.loadTenantById(upperCaseIdentifier)).usingRecursiveComparison().isEqualTo(expected);
        }
    }

    @Test
    void seesUncommittedStoreDataAndPreservesNullableColumnDefaults() {
        final FineractPlatformTenantConnection connection = transaction.execute(status -> {
            insertFixtures();
            status.setRollbackOnly();
            return service.loadTenantById(CONTROL).getConnection();
        });
        tenantsById.evict(CONTROL);
        assertThat(connection.getConnectionId()).isEqualTo(REPORT_ID);
        assertThat(connection.getInitialSize()).isZero();
        assertThat(connection.isRemoveAbandoned()).isFalse();
        assertThat(connection.getReadOnlySchemaName()).isNull();
        assertMissing(CONTROL);
    }

    @Test
    void returnsAnEmptyListWhenOnlyAConnectionExists() {
        transaction.executeWithoutResult(status -> insertUnusedConnection());
        assertThat(ThreadLocalContextUtil.getTenant()).isNull();
        assertThat(service.findAllTenants()).isEmpty();
    }

    @Test
    void listsEveryTenantWithItsOltpConnectionRegardlessOfCurrentTenant() {
        transaction.executeWithoutResult(status -> {
            insertFixtures();
            insertTenant(SHARED_TENANT_ID, "shared", "Shared", "Europe/Kyiv", OLTP_ID, REPORT_ID);
            insertUnusedConnection();
        });
        final FineractPlatformTenant primary = expectedTenant();
        final FineractPlatformTenant shared = new FineractPlatformTenant(SHARED_TENANT_ID, "shared", "Shared", "Europe/Kyiv",
                primary.getConnection());
        final FineractPlatformTenantConnection controlConnection = FineractPlatformTenantConnection.builder().connectionId(REPORT_ID)
                .schemaName("report").schemaServer("localhost").schemaServerPort("3306").schemaUsername("root")
                .schemaPassword("synthetic-report-password").autoUpdateEnabled(true).validationInterval(30000L).removeAbandonedTimeout(60)
                .logAbandoned(true).abandonWhenPercentageFull(50).testOnBorrow(true).maxActive(40).minIdle(20).maxIdle(10)
                .suspectTimeout(60).timeBetweenEvictionRunsMillis(34000).minEvictableIdleTimeMillis(60000).build();
        final FineractPlatformTenant control = new FineractPlatformTenant(CONTROL_ID, CONTROL, "Control", "UTC", controlConnection);
        final List<FineractPlatformTenant> expected = List.of(primary, shared, control);

        assertThat(ThreadLocalContextUtil.getTenant()).isNull();
        assertThat(service.findAllTenants()).usingRecursiveComparison().ignoringCollectionOrder().isEqualTo(expected);
        ThreadLocalContextUtil.setTenant(control);
        assertThat(service.findAllTenants()).usingRecursiveComparison().ignoringCollectionOrder().isEqualTo(expected);
    }

    @Test
    void listsAnUncommittedTenantOnlyUntilTheStoreTransactionRollsBack() {
        transaction.executeWithoutResult(status -> {
            insertConnections();
            insertTenant(TENANT_ID, IDENTIFIER, "Tenant 030", "UTC", OLTP_ID, REPORT_ID);
        });
        assertThat(service.findAllTenants()).extracting(FineractPlatformTenant::getId).containsExactly(TENANT_ID);
        transaction.executeWithoutResult(status -> {
            insertTenant(CONTROL_ID, CONTROL, "Control", "UTC", REPORT_ID, OLTP_ID);
            assertThat(service.findAllTenants()).extracting(FineractPlatformTenant::getId).containsExactlyInAnyOrder(TENANT_ID, CONTROL_ID);
            status.setRollbackOnly();
        });
        assertThat(service.findAllTenants()).extracting(FineractPlatformTenant::getId).containsExactly(TENANT_ID);
    }

    private void assertMissing(final String identifier) {
        assertThatThrownBy(() -> service.loadTenantById(identifier)).isInstanceOf(InvalidTenantIdentifierException.class)
                .hasMessage("The tenant identifier: " + identifier + " is not valid.")
                .hasCauseInstanceOf(EmptyResultDataAccessException.class);
    }

    private static FineractPlatformTenant expectedTenant() {
        return new FineractPlatformTenant(TENANT_ID, IDENTIFIER, "Tenant 030", "UTC",
                new FineractPlatformTenantConnection(OLTP_ID, "oltp", "oltp-host", "5433", "sample=1", "synthetic-user",
                        "synthetic-password", true, 7, 3001L, false, 23, true, 37, 41, 3, 12, 19, 2001, 4001, true, "replica-host", "5434",
                        "oltp-replica", "synthetic-reader", "synthetic-read-password", "sample=2", "synthetic-hash"));
    }

    private void insertFixtures() {
        insertConnections();
        insertTenant(TENANT_ID, IDENTIFIER, "Tenant 030", "UTC", OLTP_ID, REPORT_ID);
        insertTenant(CONTROL_ID, CONTROL, "Control", "UTC", REPORT_ID, OLTP_ID);
    }

    private void insertUnusedConnection() {
        queries.insert(tenantServerConnections).set(tenantServerConnections.id, UNUSED_CONNECTION_ID)
                .set(tenantServerConnections.schemaName, "unused").set(tenantServerConnections.schemaPassword, "synthetic-unused")
                .execute();
    }

    private void insertConnections() {
        queries.insert(tenantServerConnections).set(tenantServerConnections.id, OLTP_ID).set(tenantServerConnections.schemaName, "oltp")
                .set(tenantServerConnections.schemaServer, "oltp-host").set(tenantServerConnections.schemaServerPort, "5433")
                .set(tenantServerConnections.schemaConnectionParameters, "sample=1")
                .set(tenantServerConnections.schemaUsername, "synthetic-user")
                .set(tenantServerConnections.schemaPassword, "synthetic-password").set(tenantServerConnections.autoUpdate, 1)
                .set(tenantServerConnections.poolInitialSize, 7).set(tenantServerConnections.poolValidationInterval, 3001)
                .set(tenantServerConnections.poolRemoveAbandoned, 0).set(tenantServerConnections.poolRemoveAbandonedTimeout, 23)
                .set(tenantServerConnections.poolLogAbandoned, 1).set(tenantServerConnections.poolAbandonWhenPercentageFull, 37)
                .set(tenantServerConnections.poolMaxActive, 41).set(tenantServerConnections.poolMinIdle, 3)
                .set(tenantServerConnections.poolMaxIdle, 12).set(tenantServerConnections.poolSuspectTimeout, 19)
                .set(tenantServerConnections.poolTimeBetweenEvictionRunsMillis, 2001)
                .set(tenantServerConnections.poolMinEvictableIdleTimeMillis, 4001).set(tenantServerConnections.poolTestOnBorrow, 1)
                .set(tenantServerConnections.readonlySchemaServer, "replica-host")
                .set(tenantServerConnections.readonlySchemaServerPort, "5434")
                .set(tenantServerConnections.readonlySchemaName, "oltp-replica")
                .set(tenantServerConnections.readonlySchemaUsername, "synthetic-reader")
                .set(tenantServerConnections.readonlySchemaPassword, "synthetic-read-password")
                .set(tenantServerConnections.readonlySchemaConnectionParameters, "sample=2")
                .set(tenantServerConnections.masterPasswordHash, "synthetic-hash").execute();
        queries.insert(tenantServerConnections).set(tenantServerConnections.id, REPORT_ID).set(tenantServerConnections.schemaName, "report")
                .set(tenantServerConnections.schemaPassword, "synthetic-report-password").setNull(tenantServerConnections.poolInitialSize)
                .setNull(tenantServerConnections.poolRemoveAbandoned).execute();
    }

    private void insertTenant(final long id, final String identifier, final String name, final String timezone, final long oltpId,
            final long reportId) {
        queries.insert(tenants).set(tenants.id, id).set(tenants.identifier, identifier).set(tenants.name, name)
                .set(tenants.timezoneId, timezone).set(tenants.oltpId, oltpId).set(tenants.reportId, reportId).execute();
    }

    @Import(JdbcTenantDetailsService.class)
    @ImportAutoConfiguration(DataSourceAutoConfiguration.class)
    @EnableCaching
    static class DatabaseConfiguration {

        @Bean("hikariTenantDataSource")
        DataSource tenantStore(final DataSourceProperties properties) {
            return properties.initializeDataSourceBuilder().build();
        }

        @Bean
        SpringLiquibase tenantStoreLiquibase(@Qualifier("hikariTenantDataSource") final DataSource dataSource,
                @Value("${spring.datasource.platform}") final String platform) {
            final SpringLiquibase liquibase = new SpringLiquibase();
            liquibase.setDataSource(dataSource);
            liquibase.setChangeLog("classpath:/querydsl-test-fixtures/db/changelog/querydsl-tenant-store.xml");
            liquibase.setContexts(platform + ",tenant_store_db");
            liquibase.setDatabaseChangeLogTable("tenant_store_changelog");
            liquibase.setDatabaseChangeLogLockTable("tenant_store_changelog_lock");
            return liquibase;
        }

        @Bean
        @Primary
        DataSource routingDataSource() {
            return mock(DataSource.class);
        }

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("tenantsById");
        }
    }
}
