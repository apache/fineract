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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import javax.sql.DataSource;
import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.MySQLQueryService;
import org.apache.fineract.infrastructure.core.service.database.PostgreSQLQueryService;
import org.apache.fineract.infrastructure.core.service.tenant.TenantDetailsService;
import org.apache.fineract.test.database.DatabaseContainerTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/**
 * Starts the upgrade against real databases in the states that a release with aggregated changelogs can find, with a
 * small changelog in place of the real one.
 */
@SpringJUnitConfig(ReleaseUpgradeDatabaseTest.TestConfig.class)
class ReleaseUpgradeDatabaseTest extends DatabaseContainerTest {

    private static final String CHANGELOG = "liquibase/release-guard-test/changelog.xml";
    private static final String OLDER_RELEASE = "liquibase/release-guard-test/older-release.xml";
    private static final AtomicInteger DATABASE_NUMBER = new AtomicInteger();

    private final List<HikariDataSource> dataSources = new ArrayList<>();
    private final Map<String, String> tenantDatabases = new LinkedHashMap<>();
    private final TenantDataSourceFactory tenantDataSourceFactory = mock(TenantDataSourceFactory.class);
    private TenantDatabaseStateVerifier stateVerifier;
    private DataSource tenantStore;

    @Value("${spring.datasource.url}")
    private String url;

    @Value("${spring.datasource.username}")
    private String username;

    @Value("${spring.datasource.password}")
    private String password;

    @Value("${spring.datasource.platform}")
    private String platform;

    /** The tests build what they need themselves, the context only provides the connection of the database. */
    static class TestConfig {}

    @BeforeEach
    void setUp() {
        DatabaseTypeResolver typeResolver = mock(DatabaseTypeResolver.class);
        boolean postgreSQL = "postgresql".equals(platform);
        given(typeResolver.isPostgreSQL()).willReturn(postgreSQL);
        given(typeResolver.isMySQL()).willReturn(!postgreSQL);
        stateVerifier = new TenantDatabaseStateVerifier(new LiquibaseProperties(),
                new DatabaseIndependentQueryService(List.of(new PostgreSQLQueryService(typeResolver), new MySQLQueryService(typeResolver))),
                typeResolver);
        given(tenantDataSourceFactory.create(any())).willAnswer(call -> {
            FineractPlatformTenant tenant = call.getArgument(0);
            return connect(tenant.getConnection().getSchemaName());
        });
        tenantStore = connect(createDatabase());
    }

    @AfterEach
    void tearDown() {
        dataSources.forEach(HikariDataSource::close);
    }

    @Test
    void freshInstallRunsEverythingAndCanBeRestarted() throws Exception {
        DataSource database = connect(createDatabase());

        upgradeLikeTheApplication(database);
        Map<String, String> firstRun = execTypes(database);
        upgradeLikeTheApplication(database);

        assertThat(firstRun).containsOnlyKeys("1.18.0-guard", "1.18.0-ddl-1", "standalone", "release-1.17.0", "release-1.18.0");
        assertThat(firstRun.values()).containsOnly("EXECUTED");
        assertThat(execTypes(database)).isEqualTo(firstRun);
    }

    @Test
    void databaseOnThePreviousReleaseSkipsTheAggregatedChangeSets() throws Exception {
        DataSource database = connect(createDatabase());
        run(database, OLDER_RELEASE, "tenant_marker");

        upgradeLikeTheApplication(database);

        assertThat(execTypes(database)).containsEntry("1.18.0-ddl-1", "MARK_RAN").containsEntry("standalone", "EXECUTED")
                .containsEntry("release-1.18.0", "EXECUTED");
    }

    @Test
    void guardStopsAnOlderDatabaseAndWritesNothing() throws Exception {
        DataSource database = connect(createDatabase());
        run(database, OLDER_RELEASE, "none");

        assertThatThrownBy(() -> upgradeLikeTheApplication(database)).hasStackTraceContaining("Upgrade to 1.17.0 first");

        assertThat(execTypes(database)).containsOnlyKeys("1");
        assertThat(stateVerifier.isChangeLogEmpty(database)).isFalse();
    }

    /** Keeps anybody from adding a changeset for the initial_switch context again. */
    @Test
    void guardStopsAFreshInstallWhenAChangeSetRunsBeforeIt() throws Exception {
        DataSource database = connect(createDatabase());

        run(database, CHANGELOG, "initial_switch", "with_initial_switch");

        assertThatThrownBy(() -> run(database, CHANGELOG, "tenant_db")).hasStackTraceContaining("Upgrade to 1.17.0 first");
    }

    @Test
    void flywayStopsOnlyWithoutLiquibaseHistory() throws Exception {
        DataSource database = connect(createDatabase());
        createFlywayTable(database);
        assertThat(stateVerifier.isFlywayOnly(database)).isTrue();

        run(database, CHANGELOG, "initial_switch");
        assertThat(stateVerifier.isFirstLiquibaseMigration(database)).isFalse();
        assertThat(stateVerifier.isFlywayOnly(database)).isTrue();

        run(database, OLDER_RELEASE, "tenant_marker");
        assertThat(stateVerifier.isFlywayOnly(database)).isFalse();
    }

    @Test
    void upgradesEveryTenantThatIsReady() throws Exception {
        tenantStoreOnThePreviousRelease();
        DataSource previousRelease = tenant("previous");
        run(previousRelease, OLDER_RELEASE, "tenant_marker");
        createFlywayTable(previousRelease);
        DataSource empty = tenant("empty");
        DataSource interrupted = tenant("interrupted");
        try (Connection connection = interrupted.getConnection(); Liquibase liquibase = liquibase(connection, CHANGELOG)) {
            liquibase.update(1, new Contexts("tenant_db"), new LabelExpression());
        }
        assertThat(execTypes(interrupted)).containsOnlyKeys("1.18.0-guard");

        start(new ReleaseUpgradePath("1.18.0", "1.17.0"));

        for (DataSource database : List.of(previousRelease, empty, interrupted)) {
            assertThat(execTypes(database)).containsEntry("release-1.18.0", "EXECUTED");
        }
    }

    @Test
    void changesNothingWhenATenantIsNotReadyAndListsAllOfThem() throws Exception {
        tenantStoreOnThePreviousRelease();
        DataSource previousRelease = tenant("previous");
        run(previousRelease, OLDER_RELEASE, "tenant_marker");
        run(tenant("old-one"), OLDER_RELEASE, "none");
        run(tenant("old-two"), OLDER_RELEASE, "none");
        createFlywayTable(tenant("flyway"));

        assertThatThrownBy(() -> start(new ReleaseUpgradePath("1.18.0", "1.17.0"))).isInstanceOf(SchemaUpgradeNeededException.class)
                .hasMessageContaining("Upgrade to Fineract 1.17.0 first").hasMessageContaining("old-one, old-two.")
                .hasMessageContaining("these tenants: flyway.").hasMessageNotContaining("previous,");

        assertThat(execTypes(previousRelease)).doesNotContainKey("1.18.0-guard");
    }

    @Test
    void stopsAtAnOlderTenantStoreWithoutConnectingToTheTenants() throws Exception {
        run(tenantStore, OLDER_RELEASE, "none");

        assertThatThrownBy(() -> start(new ReleaseUpgradePath("1.18.0", "1.17.0"))).isInstanceOf(SchemaUpgradeNeededException.class)
                .hasMessageContaining("the tenant store is not on that release");

        verify(tenantDataSourceFactory, never()).create(any());
    }

    @Test
    void doesNotCheckTheTenantsOfAnEmptyTenantStore() throws Exception {
        start(new ReleaseUpgradePath("1.18.0", "1.17.0"));

        verify(tenantDataSourceFactory, never()).create(any());
    }

    @Test
    void doesNotNeedTheTenantsTableAfterAnInterruptedFirstInstall() throws Exception {
        try (Connection connection = tenantStore.getConnection(); Liquibase liquibase = liquibase(connection, CHANGELOG)) {
            liquibase.update(1, new Contexts("tenant_store_db"), new LabelExpression());
        }

        start(new ReleaseUpgradePath("1.18.0", "1.17.0"));

        verify(tenantDataSourceFactory, never()).create(any());
    }

    @Test
    void showsTheMessageOfTheGuardForEveryTenantItStops() throws Exception {
        run(tenant("old-one"), OLDER_RELEASE, "none");
        run(tenant("old-two"), OLDER_RELEASE, "none");

        assertThatThrownBy(() -> start(new ReleaseUpgradePath("", ""))).hasMessageContaining("old-one").hasMessageContaining("old-two")
                .hasMessageContaining("Upgrade to 1.17.0 first: this database has neither release-1.17.0");
    }

    private void start(ReleaseUpgradePath upgradePath) throws Exception {
        FineractProperties properties = mock(FineractProperties.class, RETURNS_DEEP_STUBS);
        given(properties.getMode().isWriteEnabled()).willReturn(true);
        given(properties.getTaskExecutor().getTenantUpgradeTaskExecutorCorePoolSize()).willReturn(1);
        given(properties.getTaskExecutor().getTenantUpgradeTaskExecutorMaxPoolSize()).willReturn(1);
        given(properties.getTaskExecutor().getTenantUpgradeTaskExecutorQueueCapacity()).willReturn(10);

        ExtendedSpringLiquibaseFactory liquibaseFactory = mock(ExtendedSpringLiquibaseFactory.class);
        given(liquibaseFactory.create(any(), any(String[].class))).willAnswer(call -> springLiquibase(call.getArgument(0), CHANGELOG,
                Arrays.copyOfRange(call.getArguments(), 1, call.getArguments().length, String[].class)));
        // the small changelog is the one of a tenant, so the tenant store itself is not upgraded here
        given(liquibaseFactory.create(eq(tenantStore), any(String[].class))).willReturn(mock(ExtendedSpringLiquibase.class));

        TenantDetailsService tenantDetailsService = mock(TenantDetailsService.class);
        List<FineractPlatformTenant> tenants = tenantDatabases.entrySet().stream().map(entry -> {
            FineractPlatformTenant tenant = mock(FineractPlatformTenant.class, RETURNS_DEEP_STUBS);
            given(tenant.getTenantIdentifier()).willReturn(entry.getKey());
            given(tenant.getConnection().getSchemaName()).willReturn(entry.getValue());
            return tenant;
        }).toList();
        given(tenantDetailsService.findAllTenants()).willReturn(tenants);

        new TenantDatabaseUpgradeService(tenantDetailsService, tenantStore, properties, stateVerifier, liquibaseFactory,
                tenantDataSourceFactory, new MockEnvironment(),
                new ReleaseUpgradeVerifier(tenantStore, stateVerifier, tenantDataSourceFactory, upgradePath), List.of())
                .afterPropertiesSet();
    }

    private void tenantStoreOnThePreviousRelease() throws Exception {
        run(tenantStore, OLDER_RELEASE, "tenant_store_marker");
        JdbcTemplate jdbc = new JdbcTemplate(tenantStore);
        jdbc.execute("CREATE TABLE tenant_server_connections (id BIGINT, schema_name VARCHAR(100), schema_server VARCHAR(100), "
                + "schema_server_port VARCHAR(10), schema_connection_parameters VARCHAR(100), schema_username VARCHAR(100), "
                + "schema_password VARCHAR(100), master_password_hash VARCHAR(100))");
        jdbc.execute("CREATE TABLE tenants (id BIGINT, identifier VARCHAR(100), name VARCHAR(100), timezone_id VARCHAR(100), "
                + "oltp_id BIGINT)");
    }

    private DataSource tenant(String identifier) {
        String database = createDatabase();
        tenantDatabases.put(identifier, database);
        if (!stateVerifier.isChangeLogEmpty(tenantStore)) {
            JdbcTemplate jdbc = new JdbcTemplate(tenantStore);
            int id = tenantDatabases.size();
            jdbc.update("INSERT INTO tenant_server_connections (id, schema_name) VALUES (?, ?)", id, database);
            jdbc.update("INSERT INTO tenants (id, identifier, name, timezone_id, oltp_id) VALUES (?, ?, ?, 'UTC', ?)", id, identifier,
                    identifier, id);
        }
        return connect(database);
    }

    /**
     * The application starts Liquibase twice on a database without its table, first with the initial_switch context.
     */
    private void upgradeLikeTheApplication(DataSource database) throws Exception {
        if (stateVerifier.isFirstLiquibaseMigration(database)) {
            run(database, CHANGELOG, "tenant_db", "initial_switch");
        }
        run(database, CHANGELOG, "tenant_db");
    }

    private static void run(DataSource database, String changelog, String... contexts) throws Exception {
        springLiquibase(database, changelog, contexts).afterPropertiesSet();
    }

    private static ExtendedSpringLiquibase springLiquibase(DataSource database, String changelog, String... contexts) {
        ExtendedSpringLiquibase liquibase = new ExtendedSpringLiquibaseBuilder(new LiquibaseProperties()).withDataSource(database)
                .withResourceLoader(new DefaultResourceLoader()).withContexts(contexts).build();
        liquibase.setChangeLog("classpath:" + changelog);
        return liquibase;
    }

    private static Liquibase liquibase(Connection connection, String changelog) throws Exception {
        return new Liquibase(changelog, new ClassLoaderResourceAccessor(),
                DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection)));
    }

    private static void createFlywayTable(DataSource database) {
        new JdbcTemplate(database).execute("CREATE TABLE schema_version (version VARCHAR(50))");
    }

    private static Map<String, String> execTypes(DataSource database) {
        return new JdbcTemplate(database).queryForList("SELECT ID AS id, EXECTYPE AS exectype FROM DATABASECHANGELOG").stream()
                .collect(Collectors.toMap(row -> (String) row.get("id"), row -> (String) row.get("exectype")));
    }

    private String createDatabase() {
        String name = "upgrade_test_" + DATABASE_NUMBER.incrementAndGet();
        new JdbcTemplate(connect(databaseName())).execute("CREATE DATABASE " + name);
        return name;
    }

    /** The database that the container creates, the last part of the path of its URL. */
    private String databaseName() {
        String path = URI.create(url.substring("jdbc:".length())).getPath();
        return path.substring(1);
    }

    private HikariDataSource connect(String database) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(url.replace("/" + databaseName(), "/" + database));
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        dataSource.setMaximumPoolSize(2);
        dataSource.setMinimumIdle(0);
        dataSources.add(dataSource);
        return dataSource;
    }
}
