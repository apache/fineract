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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AggregatedChangelogInstallerTest {

    @TempDir
    Path dir;

    @Test
    void installsTheDefaultTenantAfterTheDataAndBeforeTheForeignKeys() throws IOException {
        for (String file : new String[] { "guard.xml", "ddl.xml", "dml.xml", "fk.xml", "default-tenant.xml" }) {
            Files.writeString(dir.resolve(file), "<databaseChangeLog/>");
        }
        assertThat(AggregatedChangelogInstaller.changelogs(dir, dir.resolve("default-tenant.xml"), dir.resolve("guard.xml")))
                .containsExactly(dir.resolve("guard.xml"), dir.resolve("ddl.xml"), dir.resolve("dml.xml"),
                        dir.resolve("default-tenant.xml"), dir.resolve("fk.xml"));
        assertThat(AggregatedChangelogInstaller.changelogs(dir, null, dir.resolve("guard.xml"))).containsExactly(dir.resolve("guard.xml"),
                dir.resolve("ddl.xml"), dir.resolve("dml.xml"), dir.resolve("fk.xml"));
    }

    @Test
    void runningAgainMayNotRunAnyChangeSet() {
        AggregatedChangelogInstaller.checkNothingRan("tenant", 1500, 1500);
        assertThatThrownBy(() -> AggregatedChangelogInstaller.checkNothingRan("tenant", 1500, 1502))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("ran 2 changesets on the tenant database");
    }

    @Test
    void refusesAnUnknownLastArgument() {
        assertThatThrownBy(() -> AggregatedChangelogInstaller.main(new String[] { "a", "b", "c", "d", "e", "f", "g", "h", "i", "twice" }))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("[again]");
    }

    @Test
    void refusesAMissingChangelog() throws IOException {
        Files.writeString(dir.resolve("guard.xml"), "<databaseChangeLog/>");
        Files.writeString(dir.resolve("ddl.xml"), "<databaseChangeLog/>");
        Files.writeString(dir.resolve("dml.xml"), "<databaseChangeLog/>");
        assertThatThrownBy(() -> AggregatedChangelogInstaller.changelogs(dir, null, dir.resolve("guard.xml")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("fk.xml");
    }

    @Test
    void readsTheTenantParametersFromTheApplicationEnvironment() {
        Map<String, String> parameters = AggregatedChangelogInstaller.tenantParameters(
                Map.of("FINERACT_DEFAULT_TENANTDB_PORT", "3306", "FINERACT_DEFAULT_TENANTDB_NAME", "tenant_a", "UNRELATED", "x"));
        assertThat(parameters).containsEntry("fineract.tenant.port", "3306").containsEntry("fineract.tenant.schema-name", "tenant_a")
                .containsEntry("fineract.tenant.host", "localhost").containsEntry("fineract.tenant.identifier", "default")
                .hasSameSizeAs(AggregatedChangelogGenerator.TENANT_STORE_CHANGELOG_PARAMETERS);
    }

    @Test
    void hasAnEnvironmentVariableForEveryTenantParameter() {
        assertThat(AggregatedChangelogInstaller.TENANT_PARAMETER_ENVIRONMENT.keySet())
                .containsExactlyInAnyOrderElementsOf(AggregatedChangelogGenerator.TENANT_STORE_CHANGELOG_PARAMETERS.keySet());
    }

    @Test
    void passesTheRoundingModeAsTheBackendDoes() {
        assertThat(AggregatedChangelogInstaller.tenantDatabaseParameters(Map.of()))
                .containsExactly(Map.entry("fineract.tenant.rounding-mode", "6"));
        assertThat(AggregatedChangelogInstaller.tenantDatabaseParameters(Map.of("FINERACT_CONFIG_ROUNDING_MODE", "4")))
                .containsEntry("fineract.tenant.rounding-mode", "4");
        assertThat(AggregatedChangelogInstaller.tenantDatabaseParameters(Map.of()).keySet())
                .isEqualTo(AggregatedChangelogPostProcessor.TENANT_CHANGELOG_PARAMETER_PLACEHOLDERS.keySet());
    }
}
