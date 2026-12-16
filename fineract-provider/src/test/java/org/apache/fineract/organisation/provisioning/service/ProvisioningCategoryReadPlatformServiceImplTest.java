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
package org.apache.fineract.organisation.provisioning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCategoryData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.stubbing.Answer;

/** Runs the provisioning category query through a real QueryDSL factory, so the generated SQL is checked too. */
@ExtendWith(MockitoExtension.class)
class ProvisioningCategoryReadPlatformServiceImplTest {

    @Mock
    private Connection connection;
    @Mock
    private PreparedStatement statement;

    private String executedSql;

    @BeforeEach
    void setUp() throws SQLException {
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            executedSql = invocation.getArgument(0);
            return statement;
        });
    }

    @ParameterizedTest
    @MethodSource("templates")
    void retrievesCategoriesOrderedById(final SQLTemplates templates) throws SQLException {
        when(statement.executeQuery()).thenReturn(
                resultSet(new Object[] { 1L, "STANDARD", "Punctual Payment without any dues" }, new Object[] { 2L, "LOSS", null }));
        final ProvisioningCategoryReadPlatformService service = new ProvisioningCategoryReadPlatformServiceImpl(
                new SQLQueryFactory(new Configuration(templates), () -> connection));

        final List<ProvisioningCategoryData> categories = service.retrieveAllProvisionCategories();

        assertThat(categories)
                .extracting(ProvisioningCategoryData::getId, ProvisioningCategoryData::getCategoryName,
                        ProvisioningCategoryData::getCategoryDescription)
                .containsExactly(tuple(1L, "STANDARD", "Punctual Payment without any dues"), tuple(2L, "LOSS", null));
        assertThat(executedSql).contains("pc.id", "pc.category_name", "pc.description", "from m_provision_category pc",
                "order by pc.id asc");
    }

    private static Stream<SQLTemplates> templates() {
        // The application also uses MySQLTemplates for MariaDB.
        return Stream.of(PostgreSQLTemplates.builder().build(), MySQLTemplates.builder().build());
    }

    private static ResultSet resultSet(final Object[]... rows) {
        final AtomicInteger current = new AtomicInteger(-1);
        final AtomicInteger lastColumn = new AtomicInteger();
        final Answer<Object> answer = invocation -> {
            final String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if ("wasNull".equals(method)) {
                return rows[current.get()][lastColumn.get() - 1] == null;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                lastColumn.set(column);
                final Object value = rows[current.get()][column - 1];
                return value == null ? Mockito.RETURNS_DEFAULTS.answer(invocation) : value;
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        };
        return mock(ResultSet.class, answer);
    }
}
