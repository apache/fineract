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
package org.apache.fineract.infrastructure.survey.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.fineract.infrastructure.survey.data.LikeliHoodPovertyLineData;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.jdbc.core.JdbcTemplate;

class PovertyLineServiceImplTest {

    @Test
    void mapsLikelihoodsOnPostgreSQL() throws SQLException {
        assertLikelihoods(PostgreSQLTemplates.builder().build());
    }

    @Test
    void mapsLikelihoodsOnMySQL() throws SQLException {
        assertLikelihoods(MySQLTemplates.builder().build());
    }

    private void assertLikelihoods(final SQLTemplates templates) throws SQLException {
        final Connection connection = mock(Connection.class);
        final PreparedStatement statement = mock(PreparedStatement.class);
        final List<String> sql = new ArrayList<>();
        when(connection.prepareStatement(anyString())).thenAnswer(invocation -> {
            sql.add(invocation.getArgument(0));
            return statement;
        });
        final Object[][] rows = { { 11L, "A", "First", 1 }, { 12L, "B", "Second", 0 } };
        final AtomicInteger current = new AtomicInteger(-1);
        final ResultSet result = mock(ResultSet.class, invocation -> {
            final String method = invocation.getMethod().getName();
            if ("next".equals(method)) {
                return current.incrementAndGet() < rows.length;
            }
            if (method.startsWith("get") && invocation.getArguments().length > 0 && invocation.getArgument(0) instanceof Integer column) {
                return rows[current.get()][column - 1];
            }
            return Mockito.RETURNS_DEFAULTS.answer(invocation);
        });
        when(statement.executeQuery()).thenReturn(result);
        final var factory = new SQLQueryFactory(new Configuration(templates), () -> connection);
        final var service = new PovertyLineServiceImpl(mock(JdbcTemplate.class), factory);

        final List<LikeliHoodPovertyLineData> actual = service.getLikelihoods();

        assertEquals(2, actual.size());
        assertEquals(11L, actual.get(0).getResourceId());
        assertEquals("A", actual.get(0).getLikeliHoodCode());
        assertEquals("First", actual.get(0).getLikeliHoodName());
        assertEquals(1L, actual.get(0).getEnabled());
        assertEquals(12L, actual.get(1).getResourceId());
        assertEquals(0L, actual.get(1).getEnabled());
        final String query = sql.get(0).replaceAll("\\s+", " ");
        assertTrue(query.contains("from ppi_likelihoods lkh"));
        assertTrue(query.contains("inner join ppi_likelihoods_ppi lkp"));
        assertTrue(query.contains("lkp.likelihood_id = lkh.id"));
    }
}
