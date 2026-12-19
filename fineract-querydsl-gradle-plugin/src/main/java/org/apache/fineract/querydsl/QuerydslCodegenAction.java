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
package org.apache.fineract.querydsl;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.codegen.MetaDataExporter;
import com.querydsl.sql.codegen.MetadataExporterConfigImpl;

import java.io.File;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.resource.CompositeResourceAccessor;
import liquibase.resource.DirectoryResourceAccessor;
import liquibase.resource.ResourceAccessor;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;
import org.gradle.workers.WorkAction;
import org.gradle.workers.WorkParameters;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

public abstract class QuerydslCodegenAction implements WorkAction<QuerydslCodegenAction.Parameters> {

    public interface Parameters extends WorkParameters {

        ConfigurableFileCollection getResourceRoots();

        Property<String> getChangelogFile();

        ListProperty<String> getContextRuns();

        Property<String> getPackageName();

        Property<String> getSchema();

        ListProperty<String> getInformationSchemaViews();

        ListProperty<String> getPgCatalogViews();

        Property<String> getTenantStoreChangelog();

        ListProperty<String> getTenantStoreTables();

        Property<String> getPostgresImage();

        MapProperty<String, String> getTypeMappings();

        DirectoryProperty getOutputDirectory();
    }

    @Override
    public void execute() {
        final Parameters p = getParameters();
        final List<String> tenantStoreTables = p.getTenantStoreTables().get();
        if (!tenantStoreTables.isEmpty() && p.getTenantStoreChangelog().get().isBlank()) {
            throw new IllegalArgumentException("tenantStoreChangelog is required when tenantStoreTables is configured");
        }
        final DockerImageName image = DockerImageName.parse(p.getPostgresImage().get()).asCompatibleSubstituteFor("postgres");

        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(image)) {
            postgres.start();

            migrate(p, postgres, postgres.getJdbcUrl(), p.getChangelogFile().get(),
                    p.getContextRuns().get().isEmpty() ? List.of("") : p.getContextRuns().get());

            try (Connection connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
                    postgres.getPassword())) {
                try (Statement statement = connection.createStatement()) {
                    statement.execute("drop table if exists databasechangelog, databasechangeloglock");
                }
                final DatabaseMetaData metadata = connection.getMetaData();
                export(p, metadata, p.getSchema().get(), p.getPackageName().get(), null);
                for (final String view : p.getInformationSchemaViews().get()) {
                    exportSystemView(p, metadata, "information_schema", view);
                }
                for (final String view : p.getPgCatalogViews().get()) {
                    exportSystemView(p, metadata, "pg_catalog", view);
                }
                if (!tenantStoreTables.isEmpty()) {
                    exportTenantStore(p, postgres, connection, tenantStoreTables);
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("QueryDSL SQL code generation failed", e);
        }
    }

    private static void exportTenantStore(final Parameters parameters, final PostgreSQLContainer<?> postgres,
            final Connection connection, final List<String> tables) throws Exception {
        final String schema = "querydsl_tenant_store";
        try (Statement statement = connection.createStatement()) {
            statement.execute("create schema " + schema);
        }
        final String jdbcUrl = postgres.getJdbcUrl();
        final String schemaUrl = jdbcUrl + (jdbcUrl.contains("?") ? "&" : "?") + "currentSchema=" + schema;
        migrate(parameters, postgres, schemaUrl, parameters.getTenantStoreChangelog().get(), List.of("postgresql,tenant_store_db"));
        final DatabaseMetaData metadata = connection.getMetaData();
        final String escape = metadata.getSearchStringEscape();
        final String schemaPattern = exactMetadataPattern(schema, escape);
        final String tablePattern = tables.stream().map(table -> exactMetadataPattern(table, escape)).collect(Collectors.joining(","));
        export(parameters, metadata, schemaPattern, parameters.getPackageName().get() + ".tenantstore", tablePattern);
    }

    private static void migrate(final Parameters p, final PostgreSQLContainer<?> postgres, final String jdbcUrl,
            final String changelogFile, final List<String> runs) throws Exception {
        final List<ResourceAccessor> accessors = new ArrayList<>();

        for (final File root : p.getResourceRoots().getFiles()) {
            if (root.isDirectory()) {
                accessors.add(new DirectoryResourceAccessor(root));
            }
        }
        if (accessors.isEmpty()) {
            throw new IllegalStateException("None of the configured resource roots exists: " + p.getResourceRoots().getFiles());
        }

        try (CompositeResourceAccessor resourceAccessor = new CompositeResourceAccessor(accessors.toArray(ResourceAccessor[]::new))) {
            Scope.child(Map.of(Scope.Attr.resourceAccessor.name(), resourceAccessor), () -> {
                for (final String contexts : runs) {
                    final CommandScope update = new CommandScope("update")
                            .addArgumentValue("url", jdbcUrl)
                            .addArgumentValue("username", postgres.getUsername())
                            .addArgumentValue("password", postgres.getPassword())
                            .addArgumentValue("changelogFile", changelogFile);
                    if (!contexts.isBlank()) {
                        update.addArgumentValue("contexts", contexts);
                    }
                    update.execute();
                }
            });
        }
    }

    private static void exportSystemView(final Parameters parameters, final DatabaseMetaData metadata, final String schema, final String view)
            throws SQLException {
        final String escape = metadata.getSearchStringEscape();
        final String schemaPattern = exactMetadataPattern(schema, escape);
        final String viewPattern = exactMetadataPattern(view, escape);
        final String systemViewType = "SYSTEM VIEW";
        try (ResultSet views = metadata.getTables(null, schemaPattern, viewPattern, new String[] { systemViewType })) {
            if (!views.next()) {
                throw new IllegalArgumentException("PostgreSQL system view not found: " + schema + "." + view);
            }
        }
        final Configuration configuration = new Configuration(PostgreSQLTemplates.DEFAULT);
        try (ResultSet columns = metadata.getColumns(null, schemaPattern, viewPattern, null)) {
            while (columns.next()) {
                final int baseType = columns.getInt("SOURCE_DATA_TYPE");
                if (!columns.wasNull()) {
                    final String column = columns.getString("COLUMN_NAME");
                    configuration.register(view, column, configuration.getJavaType(baseType, null, 0, 0, view, column));
                }
            }
        }

        final MetadataExporterConfigImpl config = new MetadataExporterConfigImpl();
        config.setPackageName(parameters.getPackageName().get() + "." + schema.replace("_", ""));
        config.setTargetFolder(parameters.getOutputDirectory().get().getAsFile());
        config.setSchemaPattern(schemaPattern);
        config.setTableNamePattern(viewPattern);
        config.setTableTypesToExport(systemViewType);
        config.setNamePrefix("Q");
        final MetaDataExporter exporter = new MetaDataExporter(config);
        exporter.setConfiguration(configuration);
        exporter.export(metadata);
    }

    private static String exactMetadataPattern(final String name, final String escape) {
        return name.replace(escape, escape + escape).replace("_", escape + "_").replace("%", escape + "%");
    }

    private static void export(final Parameters p, final DatabaseMetaData metadata, final String schemaPattern, final String packageName,
            final String tablePattern) throws Exception {
        final Configuration configuration = new Configuration(PostgreSQLTemplates.DEFAULT);

        for (final Map.Entry<String, String> mapping : p.getTypeMappings().get().entrySet()) {
            configuration.registerType(mapping.getKey(), Class.forName(mapping.getValue()));
        }

        final MetadataExporterConfigImpl exporterConfig = new MetadataExporterConfigImpl();
        exporterConfig.setPackageName(packageName);
        exporterConfig.setTargetFolder(p.getOutputDirectory().get().getAsFile());
        exporterConfig.setSchemaPattern(schemaPattern);
        if (tablePattern != null) {
            exporterConfig.setTableNamePattern(tablePattern);
            exporterConfig.setTableTypesToExport("TABLE");
        }
        exporterConfig.setNamePrefix("Q");

        final MetaDataExporter exporter = new MetaDataExporter(exporterConfig);
        exporter.setConfiguration(configuration);
        exporter.export(metadata);
    }
}
