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

import com.zaxxer.hikari.HikariDataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenantConnection;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Checks, before any database is changed, that the tenant store and every tenant can be upgraded to this release. The
 * guard changeset stops a single database, but by then the databases before it are already upgraded.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReleaseUpgradeVerifier {

    static final String TENANT_STORE_MARKERS = "db/changelog/tenant-store/release-markers.xml";
    static final String TENANT_MARKERS = "db/changelog/tenant/release-markers.xml";

    /**
     * The tenant store is not upgraded yet when this runs, so this must only read columns that exist in the previous
     * release. That is why it does not use TenantDetailsService.
     */
    private static final String TENANTS_SQL = "SELECT t.id, t.identifier, t.name, t.timezone_id, c.id AS connection_id, c.schema_name, "
            + "c.schema_server, c.schema_server_port, c.schema_connection_parameters, c.schema_username, c.schema_password, "
            + "c.master_password_hash FROM tenants t LEFT JOIN tenant_server_connections c ON t.oltp_id = c.id ORDER BY t.id";

    @Qualifier("hikariTenantDataSource")
    private final DataSource tenantStoreDataSource;
    private final TenantDatabaseStateVerifier databaseStateVerifier;
    private final TenantDataSourceFactory tenantDataSourceFactory;
    private final ReleaseUpgradePath upgradePath;

    public void verify() {
        if (!upgradePath.isDefined()) {
            return;
        }
        if (databaseStateVerifier.isFlywayOnly(tenantStoreDataSource)) {
            throw SchemaUpgradeNeededException.flywayOnly("the tenant store");
        }
        if (!isUpgradable(tenantStoreDataSource, TENANT_STORE_MARKERS)) {
            throw new SchemaUpgradeNeededException("Upgrade to Fineract " + upgradePath.getPreviousRelease()
                    + " first: the tenant store is not on that release. Nothing was changed.");
        }
        if (!isOnPreviousRelease(tenantStoreDataSource, TENANT_STORE_MARKERS)) {
            log.info("The tenant store is empty or its first installation was interrupted, so there are no tenants to check");
            return;
        }
        verifyTenants();
    }

    private void verifyTenants() {
        List<String> notOnPreviousRelease = new ArrayList<>();
        List<String> flywayOnly = new ArrayList<>();
        for (FineractPlatformTenant tenant : findTenants()) {
            String identifier = tenant.getTenantIdentifier();
            try (HikariDataSource dataSource = tenantDataSourceFactory.create(tenant)) {
                if (databaseStateVerifier.isFlywayOnly(dataSource)) {
                    flywayOnly.add(identifier);
                } else if (!isUpgradable(dataSource, TENANT_MARKERS)) {
                    notOnPreviousRelease.add(identifier);
                }
            } catch (RuntimeException e) {
                throw new IllegalStateException("Cannot check the database of tenant " + identifier + " before the upgrade", e);
            }
        }

        List<String> problems = new ArrayList<>();
        if (!notOnPreviousRelease.isEmpty()) {
            problems.add("Upgrade to Fineract " + upgradePath.getPreviousRelease() + " first: these tenants are not on that release: "
                    + String.join(", ", notOnPreviousRelease) + ".");
        }
        if (!flywayOnly.isEmpty()) {
            problems.add(SchemaUpgradeNeededException.flywayOnly("these tenants: " + String.join(", ", flywayOnly)).getMessage() + ".");
        }
        if (!problems.isEmpty()) {
            throw new SchemaUpgradeNeededException(String.join(" ", problems) + " Nothing was changed.");
        }
    }

    private boolean isUpgradable(DataSource dataSource, String markerFile) {
        return databaseStateVerifier.isChangeLogEmpty(dataSource) || isOnPreviousRelease(dataSource, markerFile)
                || databaseStateVerifier.hasChangeSet(dataSource, upgradePath.getGuardId());
    }

    private boolean isOnPreviousRelease(DataSource dataSource, String markerFile) {
        return databaseStateVerifier.hasChangeSet(dataSource, upgradePath.getPreviousReleaseMarkerId(), markerFile);
    }

    private List<FineractPlatformTenant> findTenants() {
        return new JdbcTemplate(tenantStoreDataSource).query(TENANTS_SQL, (rs, rowNum) -> new FineractPlatformTenant(rs.getLong("id"),
                rs.getString("identifier"), rs.getString("name"), rs.getString("timezone_id"), mapConnection(rs)));
    }

    // only what is needed to connect; the pool and read-only settings are not used here
    private static FineractPlatformTenantConnection mapConnection(ResultSet rs) throws SQLException {
        return new FineractPlatformTenantConnection(rs.getLong("connection_id"), rs.getString("schema_name"), rs.getString("schema_server"),
                rs.getString("schema_server_port"), rs.getString("schema_connection_parameters"), rs.getString("schema_username"),
                rs.getString("schema_password"), true, 0, 0, false, 0, false, 0, 0, 0, 0, 0, 0, 0, false, null, null, null, null, null,
                null, rs.getString("master_password_hash"));
    }
}
