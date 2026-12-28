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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.GenerateChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.command.core.helpers.PreCompareCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.exception.LiquibaseException;
import liquibase.sqlgenerator.SqlGeneratorFactory;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabasePasswordEncryptor;
import org.apache.fineract.infrastructure.core.service.migration.ExtendedSpringLiquibase;
import org.apache.fineract.infrastructure.core.service.migration.ExtendedSpringLiquibaseBuilder;
import org.apache.fineract.infrastructure.core.service.migration.TenantDatabaseUpgradeService;
import org.apache.fineract.infrastructure.core.service.migration.TenantPasswordEncryptionTask;
import org.apache.fineract.infrastructure.core.service.migration.TenantReadOnlyPasswordEncryptionTask;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.util.FileSystemUtils;

/**
 * Builds a fresh tenant store and a fresh tenant database through {@code db.changelog-master.xml}, the same way
 * {@link TenantDatabaseUpgradeService} does on a first start, and runs Liquibase {@code generateChangelog} on each:
 * once for the schema (DDL) and once for the data (DML).
 * <p>
 * The raw Liquibase output goes to {@code <output dir>/raw/<db type>/}, together with the list of indexes, the time
 * window of the build and, on PostgreSQL, the sequence positions. {@link AggregatedChangelogPostProcessor} then writes
 * the aggregated changelogs to {@code <output dir>/<db type>/}.
 * <p>
 * Arguments:
 * {@code <postgresql|mysql> <tenant store jdbc url> <tenant jdbc url> <username> <output dir> <release> <previous release|none> <repository root>}.
 * The password is read from the {@code AGGREGATION_DB_PASSWORD} environment variable. Both databases must be empty.
 */
public final class AggregatedChangelogGenerator {

    static final String MASTER_CHANGELOG = "classpath:/db/changelog/db.changelog-master.xml";
    static final String PASSWORD_ENV = "AGGREGATION_DB_PASSWORD";
    static final String DDL_DIFF_TYPES = "tables,columns,indexes,foreignkeys,primarykeys,uniqueconstraints,sequences,views";
    static final String DML_DIFF_TYPES = "data";
    static final String AUTHOR = "fineract";

    /**
     * Every sequence of the current schema, with the table column that owns it (serial or identity), if any, and its
     * state. {@code pg_sequences.last_value} is null when {@code is_called} is false, which is the state the
     * changelogs' own {@code setval(..., false)} calls leave behind, so the state is read from the sequence itself.
     */
    static final String SEQUENCE_POSITIONS_SQL = """
            SELECT s.sequencename, t.relname, a.attname, (xpath('/row/last_value/text()', v.state))[1]::text,
                (xpath('/row/is_called/text()', v.state))[1]::text, s.start_value
            FROM pg_sequences s
            CROSS JOIN LATERAL (SELECT query_to_xml(format('SELECT last_value, is_called FROM %I.%I', s.schemaname, s.sequencename),
                false, true, '') AS state) v
            JOIN pg_class c ON c.relname = s.sequencename AND c.relkind = 'S' AND c.relnamespace = to_regnamespace(s.schemaname)
            LEFT JOIN pg_depend d ON d.objid = c.oid AND d.classid = 'pg_class'::regclass
                AND d.refclassid = 'pg_class'::regclass AND d.deptype IN ('a', 'i')
            LEFT JOIN pg_class t ON t.oid = d.refobjid
            LEFT JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = d.refobjsubid
            WHERE s.schemaname = current_schema()
            ORDER BY s.sequencename
            """;

    /**
     * The update and delete rule of every foreign key: {@code table<TAB>constraint<TAB>on update<TAB>on delete}. The
     * MySQL driver reports {@code NO ACTION} as {@code RESTRICT}, so {@code generateChangelog} writes {@code RESTRICT}
     * for both; the rules are read from the database itself instead.
     */
    static final String MYSQL_FOREIGN_KEY_RULES_SQL = """
            SELECT table_name, constraint_name, update_rule, delete_rule
            FROM information_schema.referential_constraints
            WHERE constraint_schema = DATABASE()
            ORDER BY table_name, constraint_name
            """;
    static final String POSTGRESQL_FOREIGN_KEY_RULES_SQL = """
            SELECT t.relname, c.conname, rules.update_rule, rules.delete_rule
            FROM pg_constraint c
            JOIN pg_class t ON t.oid = c.conrelid
            CROSS JOIN LATERAL (SELECT
                CASE c.confupdtype WHEN 'a' THEN 'NO ACTION' WHEN 'r' THEN 'RESTRICT' WHEN 'c' THEN 'CASCADE'
                    WHEN 'n' THEN 'SET NULL' WHEN 'd' THEN 'SET DEFAULT' END AS update_rule,
                CASE c.confdeltype WHEN 'a' THEN 'NO ACTION' WHEN 'r' THEN 'RESTRICT' WHEN 'c' THEN 'CASCADE'
                    WHEN 'n' THEN 'SET NULL' WHEN 'd' THEN 'SET DEFAULT' END AS delete_rule) rules
            WHERE c.contype = 'f' AND c.connamespace = current_schema()::regnamespace
            ORDER BY t.relname, c.conname
            """;

    /**
     * Every check constraint: {@code table<TAB>constraint<TAB>CHECK (condition)}. Liquibase's open-source
     * {@code generateChangelog} leaves them out. MySQL stores the quotes of string literals in the condition escaped
     * ({@code \'}).
     */
    static final String MYSQL_CHECK_CONSTRAINTS_SQL = """
            SELECT t.table_name, t.constraint_name, CONCAT('CHECK (', REPLACE(c.check_clause, '\\\\''', ''''), ')')
            FROM information_schema.table_constraints t
            JOIN information_schema.check_constraints c ON c.constraint_schema = t.constraint_schema
                AND c.constraint_name = t.constraint_name
            WHERE t.constraint_schema = DATABASE() AND t.constraint_type = 'CHECK'
            ORDER BY t.table_name, t.constraint_name
            """;
    static final String POSTGRESQL_CHECK_CONSTRAINTS_SQL = """
            SELECT t.relname, c.conname, pg_get_constraintdef(c.oid)
            FROM pg_constraint c
            JOIN pg_class t ON t.oid = c.conrelid
            WHERE c.contype = 'c' AND c.connamespace = current_schema()::regnamespace
            ORDER BY t.relname, c.conname
            """;

    /**
     * MySQL: the {@code TINYINT(1)} columns, {@code table<TAB>column}. The driver reports them as {@code BIT} unless
     * {@code tinyInt1isBit} is off, and then {@code generateChangelog} writes {@code TINYINT(3)}; either way the
     * {@code (1)} is lost. On MariaDB these include the {@code boolean} columns; on MySQL only the ones the changelogs
     * create as {@code TINYINT(1)}. The {@code boolean} columns come from the {@link ColumnTypeRecorder} as well.
     */
    static final String MYSQL_TINYINT1_COLUMNS_SQL = """
            SELECT table_name, column_name
            FROM information_schema.columns
            WHERE table_schema = DATABASE() AND column_type = 'tinyint(1)'
            ORDER BY table_name, column_name
            """;

    /**
     * MySQL: the character set and collation of the database. The standalone changelogs set them with
     * {@code ALTER DATABASE} (tenant {@code 0218}, tenant store {@code 0011}), which {@code generateChangelog} does not
     * see.
     */
    // The collation that tenant 0218 and tenant store 0011 give the database; see checkMysqlCollation
    static final String MYSQL_COLLATION = "utf8mb4_unicode_ci";

    static final String MYSQL_DATABASE_CHARSET_SQL = "SELECT @@character_set_database, @@collation_database";

    /**
     * PostgreSQL: the extensions of the database, which the standalone changelogs create with plain SQL.
     */
    static final String POSTGRESQL_EXTENSIONS_SQL = "SELECT extname FROM pg_extension WHERE extname <> 'plpgsql' ORDER BY extname";

    // Placeholders that the post-processing turns back into ${parameter}
    static final Map<String, String> TENANT_CHANGELOG_PARAMETERS = AggregatedChangelogPostProcessor.TENANT_CHANGELOG_PARAMETER_PLACEHOLDERS;

    /**
     * The tenant store changelogs read the default tenant's connection details from these parameters (see
     * {@code spring.liquibase.parameters.*} in application.properties). The values are the application.properties
     * defaults. The rows that hold them are not meant to end up in the aggregated files as they are: they depend on
     * runtime properties and the encryption key, so they are kept in a hand-written parameterized changelog instead.
     */
    static final Map<String, String> TENANT_STORE_CHANGELOG_PARAMETERS = Map.ofEntries(Map.entry("fineract.tenant.identifier", "default"),
            Map.entry("fineract.tenant.description", "Default Demo Tenant"), Map.entry("fineract.tenant.timezone", "Asia/Kolkata"),
            Map.entry("fineract.tenant.schema-name", "fineract_default"), Map.entry("fineract.tenant.host", "localhost"),
            Map.entry("fineract.tenant.port", "5432"), Map.entry("fineract.tenant.username", "root"),
            Map.entry("fineract.tenant.password", "postgres"), Map.entry("fineract.tenant.parameters", ""),
            Map.entry("fineract.tenant.read-only-host", ""), Map.entry("fineract.tenant.read-only-port", ""),
            Map.entry("fineract.tenant.read-only-username", ""), Map.entry("fineract.tenant.read-only-password", ""),
            Map.entry("fineract.tenant.read-only-parameters", ""), Map.entry("fineract.tenant.read-only-name", ""));

    // Same default as fineract.tenant.master-password in application.properties
    static final String MASTER_PASSWORD = "fineract";

    private AggregatedChangelogGenerator() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 8) {
            throw new IllegalArgumentException(
                    "Usage: AggregatedChangelogGenerator <postgresql|mysql> <tenant store jdbc url> <tenant jdbc url> <username> <output dir> <release> <previous release|none> <repository root>");
        }
        String dbType = args[0].toLowerCase(Locale.ROOT);
        if (!List.of("postgresql", "mysql").contains(dbType)) {
            throw new IllegalArgumentException("Database type must be postgresql or mysql, not " + args[0]);
        }
        String tenantStoreUrl = args[1];
        String tenantUrl = args[2];
        String username = args[3];
        String password = System.getenv().getOrDefault(PASSWORD_ENV, "");
        Path rawDir = Path.of(args[4]).resolve("raw").resolve(dbType);
        Path outputDir = Path.of(args[4]).resolve(dbType);
        String release = args[5];
        String previousRelease = args[6];
        AggregatedChangelogPostProcessor.checkReleases(release, previousRelease);
        // Never leave a previous run available to copy if generation fails.
        FileSystemUtils.deleteRecursively(outputDir);
        FileSystemUtils.deleteRecursively(rawDir);
        if (!"none".equals(previousRelease)) {
            ChangelogArchiver.verifyReleaseChangelogs(Path.of(args[7]), previousRelease);
        }

        System.setProperty("liquibase.analytics.enabled", "false");
        Properties connectionProperties = new Properties();
        connectionProperties.setProperty("user", username);
        connectionProperties.setProperty("password", password);
        if ("mysql".equals(dbType)) {
            // Otherwise the MySQL driver reports TINYINT(1) columns as BIT, and generateChangelog writes BIT(1)
            connectionProperties.setProperty("tinyInt1isBit", "false");
        }
        try (Connection tenantStore = DriverManager.getConnection(tenantStoreUrl, connectionProperties);
                Connection tenant = DriverManager.getConnection(tenantUrl, connectionProperties)) {
            checkEmpty(tenantStore);
            checkEmpty(tenant);
            if ("mysql".equals(dbType)) {
                checkMysqlSource(tenantStore);
                checkMysqlSource(tenant);
            }
            LocalDateTime tenantStoreStart = databaseTime(tenantStore);
            ColumnTypeRecorder tenantStoreTypes = new ColumnTypeRecorder();
            withRecorder(tenantStoreTypes, () -> buildTenantStore(tenantStore, dbType));
            generateDdlAndDml(tenantStore, dbType, rawDir.resolve("tenant-store"), tenantStoreStart, databaseTime(tenantStore),
                    tenantStoreTypes);
            LocalDateTime tenantStart = databaseTime(tenant);
            ColumnTypeRecorder tenantTypes = new ColumnTypeRecorder();
            withRecorder(tenantTypes, () -> buildTenantDatabase(tenant, dbType));
            generateDdlAndDml(tenant, dbType, rawDir.resolve("tenant"), tenantStart, databaseTime(tenant), tenantTypes);
        }
        AggregatedChangelogPostProcessor.process(dbType, rawDir, outputDir, release, previousRelease);
    }

    /**
     * The standalone changelogs run on the collation the database was created with until tenant {@code 0218} and tenant
     * store {@code 0011} switch it to {@code utf8mb4_unicode_ci}, and some of their preconditions depend on it:
     * {@code 0002} inserts the permission {@code 'CREATE_STANDINGINSTRUCTION '} with a trailing space, and {@code 0194}
     * only adds {@code 'CREATE_STANDINGINSTRUCTION'} if no equal code exists. {@code utf8mb4_unicode_ci} (like
     * MariaDB's defaults) ignores trailing spaces, MySQL 8's default {@code utf8mb4_0900_ai_ci} does not, so on a
     * database created with the MySQL default the generated files get an extra permission and the later ids move.
     */
    static void checkMysqlCollation(String collation) {
        if (!MYSQL_COLLATION.equalsIgnoreCase(collation)) {
            throw new IllegalStateException("The database collation is " + collation + ", but the changelogs must be generated on "
                    + MYSQL_COLLATION + ". Create the databases with CREATE DATABASE <name> CHARACTER SET utf8mb4 COLLATE "
                    + MYSQL_COLLATION + ", or start MySQL with --character-set-server=utf8mb4 --collation-server=" + MYSQL_COLLATION + ".");
        }
    }

    private static void checkMysqlSource(Connection connection) throws SQLException {
        // The JDBC URL and driver can both say MySQL when the server is MariaDB.
        try (Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT VERSION(), @@version_comment, @@collation_database")) {
            resultSet.next();
            checkMysqlServer(resultSet.getString(1), resultSet.getString(2));
            checkMysqlCollation(resultSet.getString(3));
        }
    }

    static void checkMysqlServer(String version, String comment) {
        if ((version + " " + comment).toLowerCase(Locale.ROOT).contains("mariadb")) {
            throw new IllegalStateException("Generate the shared changelogs on MySQL. MariaDB reports JSON columns as LONGTEXT.");
        }
    }

    private static void generateDdlAndDml(Connection connection, String dbType, Path outputDir, LocalDateTime buildStart,
            LocalDateTime buildEnd, ColumnTypeRecorder columnTypeRecorder) throws Exception {
        Files.createDirectories(outputDir);
        Files.write(outputDir.resolve(AggregatedChangelogPostProcessor.BUILD_WINDOW_FILE), List.of(buildStart + "\t" + buildEnd),
                StandardCharsets.UTF_8);
        generateChangelog(connection, outputDir.resolve("ddl.xml"), DDL_DIFF_TYPES);
        generateChangelog(connection, outputDir.resolve("dml.xml"), DML_DIFF_TYPES);
        writeIndexes(connection, outputDir.resolve(AggregatedChangelogPostProcessor.INDEXES_FILE));
        boolean postgresql = "postgresql".equals(dbType);
        writeQueryResult(connection, postgresql ? POSTGRESQL_FOREIGN_KEY_RULES_SQL : MYSQL_FOREIGN_KEY_RULES_SQL,
                outputDir.resolve(AggregatedChangelogPostProcessor.FOREIGN_KEY_RULES_FILE));
        writeQueryResult(connection, postgresql ? POSTGRESQL_CHECK_CONSTRAINTS_SQL : MYSQL_CHECK_CONSTRAINTS_SQL,
                outputDir.resolve(AggregatedChangelogPostProcessor.CHECK_CONSTRAINTS_FILE));
        if (!postgresql) {
            writeQueryResult(connection, MYSQL_TINYINT1_COLUMNS_SQL,
                    outputDir.resolve(AggregatedChangelogPostProcessor.TINYINT1_COLUMNS_FILE));
            Files.write(outputDir.resolve(AggregatedChangelogPostProcessor.COLUMN_TYPES_FILE), columnTypeRecorder.lines(),
                    StandardCharsets.UTF_8);
            writeQueryResult(connection, MYSQL_DATABASE_CHARSET_SQL,
                    outputDir.resolve(AggregatedChangelogPostProcessor.DATABASE_CHARSET_FILE));
        }
        if (postgresql) {
            writeSequencePositions(connection, outputDir.resolve(AggregatedChangelogPostProcessor.SEQUENCES_FILE));
            writeQueryResult(connection, POSTGRESQL_EXTENSIONS_SQL,
                    outputDir.resolve(AggregatedChangelogPostProcessor.POSTGRESQL_EXTENSIONS_FILE));
        }
    }

    @FunctionalInterface
    interface Build {

        void run() throws LiquibaseException;
    }

    /**
     * Runs a build of a source database with the recorder registered, so it sees every statement Liquibase runs. The
     * factory is reset before and after: it caches the generators of each statement type and only clears that cache on
     * {@code register} when it has no generators yet, so a statement type it has seen before would skip the recorder
     * (or keep using an old one).
     */
    static void withRecorder(ColumnTypeRecorder recorder, Build build) throws LiquibaseException {
        SqlGeneratorFactory.reset();
        SqlGeneratorFactory.getInstance().register(recorder);
        try {
            build.run();
        } finally {
            SqlGeneratorFactory.reset();
        }
    }

    /**
     * The current time of the database, as the database writes it into a {@code TIMESTAMP} or {@code DATETIME} column
     * on this connection. The time before and after the build of the source database is written to
     * {@code build-window.tsv}, so the post-processor can find the values the changelogs set to the time of the
     * install.
     */
    static LocalDateTime databaseTime(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery("SELECT LOCALTIMESTAMP")) {
            resultSet.next();
            return resultSet.getObject(1, LocalDateTime.class);
        }
    }

    /**
     * Writes the rows of a query, one per line, columns separated by tabs, line breaks and tabs in values replaced by
     * spaces.
     */
    static void writeQueryResult(Connection connection, String sql, Path file) throws SQLException, IOException {
        List<String> lines = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet resultSet = statement.executeQuery(sql)) {
            int columns = resultSet.getMetaData().getColumnCount();
            while (resultSet.next()) {
                List<String> values = new ArrayList<>();
                for (int i = 1; i <= columns; i++) {
                    values.add(Objects.toString(resultSet.getString(i), "").replaceAll("[\\t\\r\\n]+", " "));
                }
                lines.add(String.join("\t", values));
            }
        }
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    /**
     * Writes every index of the source database except the primary keys, one per line:
     * {@code table<TAB>index<TAB>unique<TAB>columns<TAB>filter}, columns comma separated in index order, a descending
     * one with {@code " DESC"} after it. On both databases this includes the indexes behind unique constraints, and on
     * MySQL the ones behind foreign keys. The post-processor uses it to keep the source names and to add back the
     * indexes {@code generateChangelog} leaves out.
     */
    static void writeIndexes(Connection connection, Path file) throws SQLException, IOException {
        DatabaseMetaData metaData = connection.getMetaData();
        String catalog = connection.getCatalog();
        String schema = connection.getSchema();
        List<String> tables = new ArrayList<>();
        try (ResultSet resultSet = metaData.getTables(catalog, schema, "%", new String[] { "TABLE" })) {
            while (resultSet.next()) {
                String table = resultSet.getString("TABLE_NAME");
                if (!table.toUpperCase(Locale.ROOT).startsWith("DATABASECHANGELOG")) {
                    tables.add(table);
                }
            }
        }
        List<String> lines = new ArrayList<>();
        for (String table : tables) {
            Set<String> primaryKeys = new HashSet<>();
            try (ResultSet resultSet = metaData.getPrimaryKeys(catalog, schema, table)) {
                while (resultSet.next()) {
                    primaryKeys.add(resultSet.getString("PK_NAME"));
                }
            }
            Map<String, Boolean> unique = new TreeMap<>();
            Map<String, Map<Integer, String>> columns = new TreeMap<>();
            Map<String, String> filters = new TreeMap<>();
            try (ResultSet resultSet = metaData.getIndexInfo(catalog, schema, table, false, false)) {
                while (resultSet.next()) {
                    String name = resultSet.getString("INDEX_NAME");
                    if (name == null || resultSet.getShort("TYPE") == DatabaseMetaData.tableIndexStatistic || primaryKeys.contains(name)) {
                        continue;
                    }
                    String column = resultSet.getString("COLUMN_NAME");
                    if ("D".equals(resultSet.getString("ASC_OR_DESC"))) {
                        column += " DESC";
                    }
                    unique.put(name, !resultSet.getBoolean("NON_UNIQUE"));
                    columns.computeIfAbsent(name, key -> new TreeMap<>()).put((int) resultSet.getShort("ORDINAL_POSITION"), column);
                    filters.put(name, Objects.toString(resultSet.getString("FILTER_CONDITION"), ""));
                }
            }
            for (Map.Entry<String, Boolean> index : unique.entrySet()) {
                String name = index.getKey();
                lines.add(String.join("\t", table, name, index.getValue().toString(), String.join(",", columns.get(name).values()),
                        filters.get(name).replaceAll("\\s+", " ")));
            }
        }
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    /**
     * Writes the state of every PostgreSQL sequence that has been used or set, one per line:
     * {@code sequence<TAB>table<TAB>column<TAB>last value<TAB>is called}, with table and column empty when no column
     * owns the sequence. Sequences still at their start are left out, because a freshly created one is in the same
     * state.
     */
    static void writeSequencePositions(Connection connection, Path file) throws SQLException, IOException {
        List<String> lines = new ArrayList<>();
        try (Statement statement = connection.createStatement(); ResultSet sequences = statement.executeQuery(SEQUENCE_POSITIONS_SQL)) {
            while (sequences.next()) {
                boolean called = Boolean.parseBoolean(sequences.getString(5));
                if (!called && sequences.getLong(4) == sequences.getLong(6)) {
                    continue;
                }
                lines.add(String.join("\t", sequences.getString(1), Objects.toString(sequences.getString(2), ""),
                        Objects.toString(sequences.getString(3), ""), sequences.getString(4), Boolean.toString(called)));
            }
        }
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    /**
     * Runs the master changelog twice, like the first start of the tenant store: the {@code initial_switch} run, then
     * the normal run. The tenant store changelogs run the real password encryption {@code customChange} tasks, so they
     * get a {@link DatabasePasswordEncryptor} first.
     */
    static void buildTenantStore(Connection connection, String dbType) throws LiquibaseException {
        initPasswordEncryptionTasks();
        String[] initialSwitchRun = { TenantDatabaseUpgradeService.TENANT_STORE_DB_CONTEXT,
                TenantDatabaseUpgradeService.INITIAL_SWITCH_CONTEXT, dbType };
        String[] normalRun = { TenantDatabaseUpgradeService.TENANT_STORE_DB_CONTEXT, dbType };
        update(connection, TENANT_STORE_CHANGELOG_PARAMETERS, initialSwitchRun);
        update(connection, TENANT_STORE_CHANGELOG_PARAMETERS, normalRun);
    }

    /**
     * The encryption tasks get their {@link DatabasePasswordEncryptor} from the Spring context (they keep it in a
     * static field). This gives them one that uses the default master password, without starting the application.
     */
    static void initPasswordEncryptionTasks() {
        FineractProperties properties = new FineractProperties();
        FineractProperties.FineractTenantProperties tenant = new FineractProperties.FineractTenantProperties();
        tenant.setMasterPassword(MASTER_PASSWORD);
        tenant.setEncryption(DatabasePasswordEncryptor.DEFAULT_ENCRYPTION);
        properties.setTenant(tenant);
        // DatabasePasswordEncryptor reads this fallback even when the tenant master password is set
        FineractProperties.FineractDatabaseProperties database = new FineractProperties.FineractDatabaseProperties();
        database.setDefaultMasterPassword(MASTER_PASSWORD);
        properties.setDatabase(database);
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            context.registerBean(DatabasePasswordEncryptor.class, () -> new DatabasePasswordEncryptor(properties));
            context.refresh();
            new TenantPasswordEncryptionTask().setApplicationContext(context);
            new TenantReadOnlyPasswordEncryptionTask().setApplicationContext(context);
        }
    }

    /**
     * Runs the master changelog twice, like the first start of a tenant: the {@code initial_switch} run, then the
     * normal run.
     */
    static void buildTenantDatabase(Connection connection, String dbType) throws LiquibaseException {
        String[] initialSwitchRun = { TenantDatabaseUpgradeService.TENANT_DB_CONTEXT, TenantDatabaseUpgradeService.CUSTOM_CHANGELOG_CONTEXT,
                TenantDatabaseUpgradeService.INITIAL_SWITCH_CONTEXT, dbType };
        String[] normalRun = { TenantDatabaseUpgradeService.TENANT_DB_CONTEXT, TenantDatabaseUpgradeService.CUSTOM_CHANGELOG_CONTEXT,
                dbType };
        update(connection, TENANT_CHANGELOG_PARAMETERS, initialSwitchRun);
        update(connection, TENANT_CHANGELOG_PARAMETERS, normalRun);
    }

    private static void update(Connection connection, Map<String, String> parameters, String... contexts) throws LiquibaseException {
        LiquibaseProperties properties = new LiquibaseProperties();
        properties.setChangeLog(MASTER_CHANGELOG);
        properties.setParameters(new LinkedHashMap<>(parameters));
        ExtendedSpringLiquibase liquibase = new ExtendedSpringLiquibaseBuilder(properties)
                .withDataSource(new SingleConnectionDataSource(connection, true)).withResourceLoader(new DefaultResourceLoader())
                .withContexts(contexts).build();
        liquibase.afterPropertiesSet();
    }

    /**
     * Runs {@code generateChangelog}. No {@code excludeObjects} is set: Liquibase leaves out its own tables anyway, and
     * with {@code excludeObjects} set Liquibase 4.33 selects the data columns in double quotes, which MySQL reads as
     * string literals.
     */
    static void generateChangelog(Connection connection, Path changelogFile, String diffTypes) throws Exception {
        Database database = DatabaseFactory.getInstance().findCorrectDatabaseImplementation(new JdbcConnection(connection));
        Scope.child(Map.of(),
                () -> new CommandScope(GenerateChangelogCommandStep.COMMAND_NAME)
                        .addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                        .addArgumentValue(GenerateChangelogCommandStep.CHANGELOG_FILE_ARG, changelogFile.toString())
                        .addArgumentValue(GenerateChangelogCommandStep.AUTHOR_ARG, AUTHOR)
                        .addArgumentValue(GenerateChangelogCommandStep.OVERWRITE_OUTPUT_FILE_ARG, Boolean.TRUE)
                        .addArgumentValue(PreCompareCommandStep.DIFF_TYPES_ARG, diffTypes).execute());
    }

    /**
     * The source database must be built from nothing, so the generated files hold exactly what the changelogs create.
     */
    static void checkEmpty(Connection connection) throws SQLException {
        try (ResultSet tables = connection.getMetaData().getTables(connection.getCatalog(), connection.getSchema(), "%",
                new String[] { "TABLE" })) {
            if (tables.next()) {
                throw new IllegalStateException("The source database must be empty, but it has table " + tables.getString("TABLE_NAME"));
            }
        }
    }
}
