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
package org.apache.fineract.infrastructure.dataqueries.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

class DatatableConstraintSqlGeneratorDatabaseTest extends QuerydslDatabaseTest {

    // Upper case and a space only work when the names are quoted
    private static final String TABLE = "Client Details";
    private static final String CONSTRAINT = "uk_Client Details_column";
    // The column Liquibase would pick if it read " asc" or " desc" at the end of a column name as a sort order
    private static final String OTHER_COLUMN = "Sort";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Value("${spring.datasource.platform}")
    private String platform;

    private DatatableConstraintSqlGenerator underTest;
    private String quote;

    @BeforeEach
    void setUp() {
        final boolean postgres = "postgresql".equals(platform);
        final DatabaseTypeResolver databaseTypeResolver = mock(DatabaseTypeResolver.class);
        when(databaseTypeResolver.databaseType()).thenReturn(postgres ? DatabaseType.POSTGRESQL : DatabaseType.MYSQL);
        underTest = new DatatableConstraintSqlGenerator(databaseTypeResolver);
        quote = postgres ? "\"" : "`";
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.execute("drop table if exists " + quoted(TABLE));
    }

    // "order" is a reserved word
    @ParameterizedTest
    @ValueSource(strings = { "order", "Sort asc", "Sort desc" })
    void addedConstraintRejectsDuplicatesInItsColumnOnly(final String columnName) {
        jdbcTemplate.execute(
                "create table " + quoted(TABLE) + " (" + quoted(OTHER_COLUMN) + " varchar(20), " + quoted(columnName) + " varchar(20))");
        insert(columnName, "A", "1");

        underTest.addUniqueConstraint(TABLE, columnName, CONSTRAINT).forEach(jdbcTemplate::execute);

        insert(columnName, "A", "2");
        assertThatThrownBy(() -> insert(columnName, "B", "1")).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbcTemplate.queryForObject("select count(*) from " + quoted(TABLE), Integer.class)).isEqualTo(2);
    }

    private void insert(final String columnName, final String otherValue, final String value) {
        jdbcTemplate.update("insert into " + quoted(TABLE) + " (" + quoted(OTHER_COLUMN) + ", " + quoted(columnName) + ") values (?, ?)",
                otherValue, value);
    }

    private String quoted(final String name) {
        return quote + name + quote;
    }
}
