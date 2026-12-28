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

import com.zaxxer.hikari.HikariDataSource;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Runs a small changelog on PostgreSQL with {@link ExtendedSpringLiquibase} and a list of changesets to skip.
 */
@Testcontainers(disabledWithoutDocker = true)
class ExtendedSpringLiquibaseSkipChangeSetsPostgresTest {

    private static final String CHANGELOG = "liquibase/skip-changesets-test/changelog.xml";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    private HikariDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA public CASCADE");
        jdbc.execute("CREATE SCHEMA public");
    }

    @AfterEach
    void tearDown() {
        dataSource.close();
    }

    @Test
    void marksTheListedChangeSetsAsRanWithoutExecution() throws Exception {
        update(List.of(CHANGELOG + "::2::fineract", "classpath:" + CHANGELOG + "::3::fineract"));

        assertThat(execTypes())
                .containsExactlyInAnyOrderEntriesOf(Map.of("1", "EXECUTED", "2", "MARK_RAN", "3", "MARK_RAN", "4", "EXECUTED"));
        assertThat(tableExists("skip_test_one")).isTrue();
        assertThat(tableExists("skip_test_two")).isFalse();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM skip_test_one", Integer.class)).isEqualTo(1);
    }

    @Test
    void usesTheContextsForChangeLogPropertiesWhenItSkipsChangeSets() throws Exception {
        update(List.of(CHANGELOG + "::2::fineract"));

        assertThat(jdbc.queryForObject("SELECT name FROM skip_test_one WHERE id = 1", String.class)).isEqualTo("postgresql");
    }

    @Test
    void runsAllChangeSetsWhenTheListIsEmpty() throws Exception {
        update(List.of());

        assertThat(execTypes())
                .containsExactlyInAnyOrderEntriesOf(Map.of("1", "EXECUTED", "2", "EXECUTED", "3", "EXECUTED", "4", "EXECUTED"));
        assertThat(tableExists("skip_test_two")).isTrue();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM skip_test_one", Integer.class)).isEqualTo(2);
    }

    @Test
    void doesNotChangeAChangeSetThatRanBefore() throws Exception {
        update(List.of());

        update(List.of(CHANGELOG + "::2::fineract"));

        assertThat(execTypes()).containsEntry("2", "EXECUTED");
        assertThat(tableExists("skip_test_two")).isTrue();
    }

    @Test
    void doesNotRunASkippedChangeSetLater() throws Exception {
        update(List.of(CHANGELOG + "::2::fineract"));

        update(List.of());

        assertThat(execTypes()).containsEntry("2", "MARK_RAN");
        assertThat(tableExists("skip_test_two")).isFalse();
    }

    private void update(List<String> skippedChangeSets) throws Exception {
        ExtendedSpringLiquibase liquibase = new ExtendedSpringLiquibaseBuilder(new LiquibaseProperties()).withDataSource(dataSource)
                .withResourceLoader(new DefaultResourceLoader()).withContext("postgresql").withSkippedChangeSets(skippedChangeSets).build();
        liquibase.setChangeLog("classpath:" + CHANGELOG);
        liquibase.afterPropertiesSet();
    }

    private Map<String, String> execTypes() {
        return jdbc.queryForList("SELECT id, exectype FROM databasechangelog").stream()
                .collect(Collectors.toMap(row -> (String) row.get("id"), row -> (String) row.get("exectype")));
    }

    private boolean tableExists(String tableName) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT to_regclass(?) IS NOT NULL", Boolean.class, "public." + tableName));
    }
}
