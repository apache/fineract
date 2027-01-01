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
package org.apache.fineract.infrastructure.core.service.migration.aggregation;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import liquibase.Scope;
import liquibase.changelog.ChangeLogParameters;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.DirectoryResourceAccessor;

/**
 * Installs a fresh tenant store and a fresh tenant database from the generated guard and aggregated changelogs:
 * {@code ddl.xml}, {@code dml.xml}, for the tenant store the generated {@code default-tenant.xml}, then {@code fk.xml}
 * and the standalone PostgreSQL trigram indexes when present. The CI check {@code verify-liquibase-aggregated-diff.yml}
 * compares the result with a database built through the standalone changelogs of the release.
 * <p>
 * The tenant store changelog parameters ({@code fineract.tenant.*}) have the defaults of application.properties and are
 * read from the same {@code FINERACT_DEFAULT_TENANTDB_*} environment variables as the application, so both databases
 * get the same default tenant row.
 * <p>
 * Arguments: {@code <tenant store jdbc url> <tenant jdbc url> <username> <tenant store changelog dir>
 * <tenant changelog dir> <default tenant changelog> <store guard> <tenant guard> <trigram changelog>}. Each changelog
 * dir holds {@code ddl.xml}, {@code dml.xml} and {@code fk.xml}. The password is read from the
 * {@code AGGREGATION_DB_PASSWORD} environment variable. Both databases must be empty.
 * <p>
 * With a final argument {@code again}, it runs the same changelogs once more on the databases it installed, like a
 * restart of the backend: Liquibase checks every checksum, and no changeset may run. Started with other tenant
 * settings, this shows that a changed property does not stop the next start.
 */
public final class AggregatedChangelogInstaller {

    static final List<String> FILES_BEFORE_DEFAULT_TENANT = List.of("ddl.xml", "dml.xml");
    static final String FOREIGN_KEYS_FILE = "fk.xml";
    /** Last argument that runs the changelogs again on the installed databases. */
    static final String AGAIN = "again";

    /**
     * Environment variable of the application (see application.properties) for each tenant store changelog parameter.
     */
    static final Map<String, String> TENANT_PARAMETER_ENVIRONMENT = Map.ofEntries(
            Map.entry("fineract.tenant.identifier", "FINERACT_DEFAULT_TENANTDB_IDENTIFIER"),
            Map.entry("fineract.tenant.description", "FINERACT_DEFAULT_TENANTDB_DESCRIPTION"),
            Map.entry("fineract.tenant.timezone", "FINERACT_DEFAULT_TENANTDB_TIMEZONE"),
            Map.entry("fineract.tenant.schema-name", "FINERACT_DEFAULT_TENANTDB_NAME"),
            Map.entry("fineract.tenant.host", "FINERACT_DEFAULT_TENANTDB_HOSTNAME"),
            Map.entry("fineract.tenant.port", "FINERACT_DEFAULT_TENANTDB_PORT"),
            Map.entry("fineract.tenant.username", "FINERACT_DEFAULT_TENANTDB_UID"),
            Map.entry("fineract.tenant.password", "FINERACT_DEFAULT_TENANTDB_PWD"),
            Map.entry("fineract.tenant.parameters", "FINERACT_DEFAULT_TENANTDB_CONN_PARAMS"),
            Map.entry("fineract.tenant.read-only-host", "FINERACT_DEFAULT_TENANTDB_RO_HOSTNAME"),
            Map.entry("fineract.tenant.read-only-port", "FINERACT_DEFAULT_TENANTDB_RO_PORT"),
            Map.entry("fineract.tenant.read-only-username", "FINERACT_DEFAULT_TENANTDB_RO_UID"),
            Map.entry("fineract.tenant.read-only-password", "FINERACT_DEFAULT_TENANTDB_RO_PWD"),
            Map.entry("fineract.tenant.read-only-parameters", "FINERACT_DEFAULT_TENANTDB_RO_CONN_PARAMS"),
            Map.entry("fineract.tenant.read-only-name", "FINERACT_DEFAULT_TENANTDB_RO_NAME"));

    private AggregatedChangelogInstaller() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 9 && !(args.length == 10 && AGAIN.equals(args[9]))) {
            throw new IllegalArgumentException("Usage: AggregatedChangelogInstaller <tenant store jdbc url> <tenant jdbc url> <username> "
                    + "<tenant store changelog dir> <tenant changelog dir> <default tenant changelog> <store guard> <tenant guard> <trigram changelog> ["
                    + AGAIN + "]");
        }
        boolean again = args.length == 10;
        Path tenantStoreDir = Path.of(args[3]);
        Path tenantDir = Path.of(args[4]);
        Path defaultTenant = Path.of(args[5]);
        List<Path> tenantStoreChangelogs = changelogs(tenantStoreDir, defaultTenant, Path.of(args[6]));
        List<Path> tenantChangelogs = changelogs(tenantDir, null, Path.of(args[7]));
        Path trigram = Path.of(args[8]);
        if (args[1].startsWith("jdbc:postgresql:") && Files.isRegularFile(trigram)) {
            tenantChangelogs.add(trigram);
        }

        System.setProperty("liquibase.analytics.enabled", "false");
        Properties connectionProperties = new Properties();
        connectionProperties.setProperty("user", args[2]);
        connectionProperties.setProperty("password", System.getenv().getOrDefault(AggregatedChangelogGenerator.PASSWORD_ENV, ""));
        AggregatedChangelogGenerator.initPasswordEncryptionTasks();
        try (Connection tenantStore = DriverManager.getConnection(args[0], connectionProperties);
                Connection tenant = DriverManager.getConnection(args[1], connectionProperties)) {
            if (!again) {
                AggregatedChangelogGenerator.checkEmpty(tenantStore);
                AggregatedChangelogGenerator.checkEmpty(tenant);
            }
            long tenantStoreChangeSets = again ? ranChangeSets(tenantStore) : 0;
            long tenantChangeSets = again ? ranChangeSets(tenant) : 0;
            install(tenantStore, tenantStoreChangelogs, tenantParameters(System.getenv()));
            install(tenant, tenantChangelogs, tenantDatabaseParameters(System.getenv()));
            if (again) {
                checkNothingRan("tenant store", tenantStoreChangeSets, ranChangeSets(tenantStore));
                checkNothingRan("tenant", tenantChangeSets, ranChangeSets(tenant));
            }
        }
    }

    /**
     * The tenant changelog parameters, as the backend passes them: {@code fineract.tenant.rounding-mode} is
     * {@code FINERACT_CONFIG_ROUNDING_MODE}, default 6 (application.properties).
     */
    static Map<String, String> tenantDatabaseParameters(Map<String, String> environment) {
        return Map.of("fineract.tenant.rounding-mode", environment.getOrDefault("FINERACT_CONFIG_ROUNDING_MODE", "6"));
    }

    /**
     * The changelogs in install order: guard, ddl, dml, the default tenant (tenant store only), foreign keys.
     */
    static List<Path> changelogs(Path dir, Path defaultTenant, Path guard) {
        List<Path> changelogs = new ArrayList<>();
        changelogs.add(guard);
        FILES_BEFORE_DEFAULT_TENANT.forEach(file -> changelogs.add(dir.resolve(file)));
        if (defaultTenant != null) {
            changelogs.add(defaultTenant);
        }
        changelogs.add(dir.resolve(FOREIGN_KEYS_FILE));
        for (Path changelog : changelogs) {
            if (!Files.isRegularFile(changelog)) {
                throw new IllegalArgumentException("Aggregated changelog not found: " + changelog);
            }
        }
        return changelogs;
    }

    /**
     * The tenant store changelog parameters: the application.properties defaults, each replaced by its
     * {@code FINERACT_DEFAULT_TENANTDB_*} environment variable when that is set.
     */
    static Map<String, String> tenantParameters(Map<String, String> environment) {
        Map<String, String> parameters = new TreeMap<>(AggregatedChangelogGenerator.TENANT_STORE_CHANGELOG_PARAMETERS);
        TENANT_PARAMETER_ENVIRONMENT.forEach((parameter, variable) -> {
            String value = environment.get(variable);
            if (value != null) {
                parameters.put(parameter, value);
            }
        });
        return parameters;
    }

    /**
     * The number of rows in {@code DATABASECHANGELOG}, which Liquibase creates in upper case on MySQL and MariaDB and
     * in lower case on PostgreSQL.
     */
    private static long ranChangeSets(Connection connection) throws SQLException {
        String table = null;
        try (ResultSet tables = connection.getMetaData().getTables(connection.getCatalog(), connection.getSchema(), "%",
                new String[] { "TABLE" })) {
            while (tables.next()) {
                if ("databasechangelog".equalsIgnoreCase(tables.getString("TABLE_NAME"))) {
                    table = tables.getString("TABLE_NAME");
                }
            }
        }
        if (table == null) {
            throw new IllegalStateException("No DATABASECHANGELOG table: install the aggregated changelogs before running them " + AGAIN);
        }
        try (Statement statement = connection.createStatement();
                ResultSet count = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            count.next();
            return count.getLong(1);
        }
    }

    static void checkNothingRan(String database, long before, long after) {
        if (before != after) {
            throw new IllegalStateException("Running the aggregated changelogs again ran " + (after - before) + " changesets on the "
                    + database + " database; expected none");
        }
    }

    private static void install(Connection connection, List<Path> changelogs, Map<String, String> parameters) throws Exception {
        Database database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
        for (Path changelog : changelogs) {
            ChangeLogParameters changeLogParameters = new ChangeLogParameters(database);
            parameters.forEach(changeLogParameters::set);
            Path absolute = changelog.toAbsolutePath();
            Scope.child(Map.of(Scope.Attr.resourceAccessor.name(), new DirectoryResourceAccessor(absolute.getParent())),
                    () -> new CommandScope(UpdateCommandStep.COMMAND_NAME)
                            .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                            .addArgumentValue(UpdateCommandStep.CHANGELOG_FILE_ARG, absolute.getFileName().toString())
                            .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_PARAMETERS, changeLogParameters).execute());
        }
    }
}
