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

import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.MapProperty;
import org.gradle.api.provider.Property;

public abstract class QuerydslCodegenExtension {

    public abstract ConfigurableFileCollection getResourceRoots();

    public abstract ListProperty<String> getChangelogIncludes();

    public abstract ListProperty<String> getContextRuns();

    public abstract MapProperty<String, String> getChangelogParameters();

    public abstract Property<String> getChangelogFile();

    public abstract Property<String> getPackageName();

    public abstract Property<String> getSchema();

    public abstract ListProperty<String> getInformationSchemaViews();

    public abstract ListProperty<String> getPgCatalogViews();

    public abstract Property<String> getTenantStoreChangelog();

    public abstract ListProperty<String> getTenantStoreTables();

    public abstract Property<String> getPostgresImage();

    public abstract MapProperty<String, String> getTypeMappings();

    public abstract DirectoryProperty getOutputDirectory();

    public abstract Property<String> getQuerydslVersion();

    public abstract Property<String> getLiquibaseVersion();

    public abstract Property<String> getTestcontainersVersion();

    public abstract Property<String> getPostgresDriverVersion();
}
