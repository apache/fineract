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
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DatatableConstraintSqlGeneratorTest {

    @Mock
    private DatabaseTypeResolver databaseTypeResolver;

    @InjectMocks
    private DatatableConstraintSqlGenerator underTest;

    @Test
    void generatesPostgreSqlStatement() {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.POSTGRESQL);

        assertThat(underTest.addUniqueConstraint("Client Details", "order", "uk_Client Details_order"))
                .containsExactly("ALTER TABLE \"Client Details\" ADD CONSTRAINT \"uk_Client Details_order\" UNIQUE (\"order\")");
    }

    @Test
    void generatesMySqlStatement() {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.MYSQL);

        assertThat(underTest.addUniqueConstraint("Client Details", "order", "uk_Client Details_order"))
                .containsExactly("ALTER TABLE `Client Details` ADD CONSTRAINT `uk_Client Details_order` UNIQUE (`order`)");
    }

    // Liquibase reads " asc" and " desc" at the end of a column name as a sort order
    @ParameterizedTest
    @ValueSource(strings = { "Sort asc", "Sort desc", "Sort ASC", "Sort DESC" })
    void quotesAColumnNameThatEndsWithASortOrderOnPostgreSql(final String columnName) {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.POSTGRESQL);

        assertThat(underTest.addUniqueConstraint("Client Details", columnName, "uk_sort"))
                .containsExactly("ALTER TABLE \"Client Details\" ADD CONSTRAINT \"uk_sort\" UNIQUE (\"" + columnName + "\")");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Sort asc", "Sort desc", "Sort ASC", "Sort DESC" })
    void quotesAColumnNameThatEndsWithASortOrderOnMySql(final String columnName) {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.MYSQL);

        assertThat(underTest.addUniqueConstraint("Client Details", columnName, "uk_sort"))
                .containsExactly("ALTER TABLE `Client Details` ADD CONSTRAINT `uk_sort` UNIQUE (`" + columnName + "`)");
    }
}
