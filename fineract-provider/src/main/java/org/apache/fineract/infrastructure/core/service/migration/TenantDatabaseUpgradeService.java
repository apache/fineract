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
package org.apache.fineract.infrastructure.core.service.migration;

import static org.apache.commons.collections4.CollectionUtils.isNotEmpty;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.ThreadLocalScopeManager;
import liquibase.change.custom.CustomTaskChange;
import liquibase.exception.LiquibaseException;
import liquibase.exception.MigrationFailedException;
import liquibase.integration.spring.SpringLiquibase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.fineract.infrastructure.core.boot.FineractProfiles;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.tenant.TenantDetailsService;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

/**
 * A service that picks up on tenants that are configured to auto-update their specific schema on application startup.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class TenantDatabaseUpgradeService implements InitializingBean {

    public static final String TENANT_STORE_DB_CONTEXT = "tenant_store_db";
    public static final String INITIAL_SWITCH_CONTEXT = "initial_switch";
    public static final String TENANT_DB_CONTEXT = "tenant_db";
    public static final String CUSTOM_CHANGELOG_CONTEXT = "custom_changelog";

    private final TenantDetailsService tenantDetailsService;
    @Qualifier("hikariTenantDataSource")
    private final DataSource tenantDataSource;
    private final FineractProperties fineractProperties;
    private final TenantDatabaseStateVerifier databaseStateVerifier;
    private final ExtendedSpringLiquibaseFactory liquibaseFactory;
    private final TenantDataSourceFactory tenantDataSourceFactory;
    private final Environment environment;
    private final ReleaseUpgradeVerifier releaseUpgradeVerifier;

    // DO NOT REMOVE! Required for liquibase custom task initialization
    private final List<CustomTaskChange> customTaskChangesForDependencyInjection;

    static {
        System.setProperty("liquibase.analytics.enabled", "false");
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        if (notLiquibaseOnlyMode()) {
            if (databaseStateVerifier.isLiquibaseDisabled() || !fineractProperties.getMode().isWriteEnabled()) {
                log.warn("Liquibase is disabled. Not upgrading any database.");
                if (!fineractProperties.getMode().isWriteEnabled()) {
                    log.warn("Liquibase is disabled because the current instance is configured as a non-write Fineract instance");
                }
                return;
            }
        }
        try {
            Scope.setScopeManager(new ThreadLocalScopeManager());
            releaseUpgradeVerifier.verify();
            upgradeTenantStore();
            upgradeIndividualTenants();
        } catch (LiquibaseException e) {
            throw new RuntimeException("Error while migrating the schema: " + failureMessage(e), e);
        }
    }

    private boolean notLiquibaseOnlyMode() {
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        return !activeProfiles.contains(FineractProfiles.LIQUIBASE_ONLY);
    }

    private void upgradeTenantStore() throws LiquibaseException {
        log.info("Upgrading tenant store DB at {}:{}", fineractProperties.getTenant().getHost(), fineractProperties.getTenant().getPort());
        logTenantStoreDetails();
        if (databaseStateVerifier.isFlywayOnly(tenantDataSource)) {
            throw SchemaUpgradeNeededException.flywayOnly("the tenant store");
        }
        if (databaseStateVerifier.isFirstLiquibaseMigration(tenantDataSource)) {
            ExtendedSpringLiquibase liquibase = liquibaseFactory.create(tenantDataSource, TENANT_STORE_DB_CONTEXT, INITIAL_SWITCH_CONTEXT);
            liquibase.afterPropertiesSet();
        }
        SpringLiquibase liquibase = liquibaseFactory.create(tenantDataSource, TENANT_STORE_DB_CONTEXT);
        liquibase.afterPropertiesSet();
        log.info("Tenant store upgrade finished");
    }

    private void logTenantStoreDetails() {
        FineractProperties.FineractTenantProperties tenant = fineractProperties.getTenant();
        log.info("- fineract.tenant.username: {}", tenant.getUsername());
        log.info("- fineract.tenant.password: ****");
        log.info("- fineract.tenant.parameters: {}", tenant.getParameters());
        log.info("- fineract.tenant.timezone: {}", tenant.getTimezone());
        log.info("- fineract.tenant.description: {}", tenant.getDescription());
        log.info("- fineract.tenant.identifier: {}", tenant.getIdentifier());
        log.info("- fineract.tenant.name: {}", tenant.getName());
        log.info("- liquibase.analytics.enabled: {}", System.getProperty("liquibase.analytics.enabled"));

        String readOnlyUsername = tenant.getReadOnlyUsername();
        if (isNotBlank(readOnlyUsername)) {
            log.info("- fineract.tenant.readonly.username: {}", readOnlyUsername);
            log.info("- fineract.tenant.readonly.password: {}", isNotBlank(tenant.getReadOnlyPassword()) ? "****" : "");
            log.info("- fineract.tenant.readonly.parameters: {}", tenant.getReadOnlyParameters());
            log.info("- fineract.tenant.readonly.name: {}", tenant.getReadOnlyName());
        }

    }

    private void upgradeIndividualTenants() {
        log.info("Upgrading all tenants");
        List<FineractPlatformTenant> tenants = tenantDetailsService.findAllTenants();
        List<Future<String>> futures = new ArrayList<>();
        final ThreadPoolTaskExecutor tenantUpgradeThreadPoolTaskExecutor = createTenantUpgradeThreadPoolTaskExecutor();
        if (isNotEmpty(tenants)) {
            for (FineractPlatformTenant tenant : tenants) {
                futures.add(tenantUpgradeThreadPoolTaskExecutor.submit(() -> {
                    upgradeIndividualTenant(tenant);
                    return tenant.getName();
                }));
            }
        }

        List<Throwable> failures = new ArrayList<>();
        try {
            for (Future<String> future : futures) {
                try {
                    future.get();
                } catch (ExecutionException e) {
                    log.error("Tenant upgrade failed", e.getCause());
                    failures.add(e.getCause());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            failures.add(e);
        } finally {
            tenantUpgradeThreadPoolTaskExecutor.shutdown();
        }

        if (!failures.isEmpty()) {
            String messages = failures.stream().map(Throwable::getMessage).collect(Collectors.joining("; "));
            RuntimeException exception = new RuntimeException("Tenant upgrades had exceptions: " + messages, failures.get(0));
            failures.stream().skip(1).forEach(exception::addSuppressed);
            throw exception;
        }
        log.info("Tenant upgrades have successfully finished");
    }

    private ThreadPoolTaskExecutor createTenantUpgradeThreadPoolTaskExecutor() {
        ThreadPoolTaskExecutor threadPoolTaskExecutor = new ThreadPoolTaskExecutor();
        threadPoolTaskExecutor.setCorePoolSize(fineractProperties.getTaskExecutor().getTenantUpgradeTaskExecutorCorePoolSize());
        threadPoolTaskExecutor.setMaxPoolSize(fineractProperties.getTaskExecutor().getTenantUpgradeTaskExecutorMaxPoolSize());
        threadPoolTaskExecutor.setQueueCapacity(fineractProperties.getTaskExecutor().getTenantUpgradeTaskExecutorQueueCapacity());
        threadPoolTaskExecutor.initialize();
        return threadPoolTaskExecutor;
    }

    /**
     * Upgrade each tenant's database
     *
     * Good to know: Each tenant's identifier is provided as a context variable to avoid caching of the liquibase
     * migration (it was introduced as part of v4.21.0)
     */
    private void upgradeIndividualTenant(FineractPlatformTenant tenant) throws LiquibaseException {
        try {
            ThreadLocalContextUtil.setTenant(tenant);
            log.info("Upgrade for tenant {} has started", tenant.getTenantIdentifier());
            try (HikariDataSource tenantDataSource = tenantDataSourceFactory.create(tenant)) {
                if (databaseStateVerifier.isFlywayOnly(tenantDataSource)) {
                    throw SchemaUpgradeNeededException.flywayOnly("tenant " + tenant.getTenantIdentifier());
                }
                // 'initial_switch' and 'custom_changelog' contexts should be controlled by the application
                // configuration
                // settings, and we should not use them to control the script order
                if (databaseStateVerifier.isFirstLiquibaseMigration(tenantDataSource)) {
                    ExtendedSpringLiquibase liquibase = liquibaseFactory.create(tenantDataSource, TENANT_DB_CONTEXT,
                            CUSTOM_CHANGELOG_CONTEXT, INITIAL_SWITCH_CONTEXT, tenant.getTenantIdentifier());
                    liquibase.afterPropertiesSet();
                }
                SpringLiquibase tenantLiquibase = liquibaseFactory.create(tenantDataSource, TENANT_DB_CONTEXT, CUSTOM_CHANGELOG_CONTEXT,
                        tenant.getTenantIdentifier());
                tenantLiquibase.afterPropertiesSet();
                log.info("Upgrade for tenant {} has finished", tenant.getTenantIdentifier());
            } catch (Exception e) {
                throw new RuntimeException("Exception while upgrading tenant " + tenant.getTenantIdentifier() + ": " + failureMessage(e),
                        e);
            }
        } finally {
            ThreadLocalContextUtil.reset();
        }
    }

    /**
     * The root cause of a failed precondition only says "Preconditions Failed", its onFailMessage is in the
     * MigrationFailedException.
     */
    private static String failureMessage(Exception e) {
        Throwable failure = ExceptionUtils.throwableOfType(e, MigrationFailedException.class);
        if (failure == null) {
            failure = ExceptionUtils.getRootCause(e);
        }
        return StringUtils.normalizeSpace(failure.getMessage());
    }
}
