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

import java.util.Locale;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TenantDatabaseStateVerifier {

    private static final String CHANGELOG_TABLE = "DATABASECHANGELOG";

    private final LiquibaseProperties liquibaseProperties;
    private final DatabaseIndependentQueryService dbQueryService;
    private final DatabaseTypeResolver databaseTypeResolver;

    public boolean isFirstLiquibaseMigration(DataSource dataSource) {
        return !dbQueryService.isTablePresent(dataSource,
                databaseTypeResolver.isPostgreSQL() ? CHANGELOG_TABLE.toLowerCase(Locale.ROOT) : CHANGELOG_TABLE);
    }

    public boolean isFlywayPresent(DataSource dataSource) {
        return dbQueryService.isTablePresent(dataSource, "schema_version");
    }

    /**
     * Liquibase creates its table before it runs the first changeset, so an interrupted first run leaves it empty.
     */
    public boolean isChangeLogEmpty(DataSource dataSource) {
        return isFirstLiquibaseMigration(dataSource) || count(dataSource, "") == 0;
    }

    /**
     * Flyway's table alone is not enough, because it is still there in the databases that Fineract moved from Flyway to
     * Liquibase.
     */
    public boolean isFlywayOnly(DataSource dataSource) {
        return isFlywayPresent(dataSource) && isChangeLogEmpty(dataSource);
    }

    public boolean hasChangeSet(DataSource dataSource, String id) {
        return !isFirstLiquibaseMigration(dataSource) && count(dataSource, " WHERE id = ? AND author = 'fineract'", id) > 0;
    }

    public boolean hasChangeSet(DataSource dataSource, String id, String fileName) {
        return !isFirstLiquibaseMigration(dataSource)
                && count(dataSource, " WHERE id = ? AND author = 'fineract' AND filename = ?", id, fileName) > 0;
    }

    public boolean isLiquibaseDisabled() {
        return !liquibaseProperties.isEnabled();
    }

    private int count(DataSource dataSource, String where, Object... args) {
        Integer count = new JdbcTemplate(dataSource).queryForObject("SELECT COUNT(*) FROM " + CHANGELOG_TABLE + where, Integer.class, args); // NOSONAR
        return count == null ? 0 : count;
    }
}
