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
package org.apache.fineract.infrastructure.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@ExtendWith(MockitoExtension.class)
class PaginationHelperTest {

    private static final String PAGE_SQL = "select x from t where a = ? limit 2 offset 4";
    private static final String COUNT_SQL = "select count(*) from t where a = ?";
    private static final Object[] ARGS = { "a" };

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private RowMapper<String> rowMapper;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private DatabaseTypeResolver databaseTypeResolver;

    private PaginationHelper underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaginationHelper(sqlGenerator, databaseTypeResolver);
    }

    @Test
    void fullPage_runsTheCountQuery() {
        stubRows(List.of("r1", "r2"));
        when(jdbcTemplate.queryForObject(COUNT_SQL, Integer.class, ARGS)).thenReturn(57);

        final Page<String> page = underTest.fetchPage(jdbcTemplate, PAGE_SQL, COUNT_SQL, ARGS, rowMapper, 4, 2);

        assertThat(page.getPageItems()).containsExactly("r1", "r2");
        assertThat(page.getTotalFilteredRecords()).isEqualTo(57);
    }

    @Test
    void lastPageWithFewerRowsThanTheLimit_givesTheTotalWithoutACount() {
        stubRows(List.of("r1"));

        final Page<String> page = underTest.fetchPage(jdbcTemplate, PAGE_SQL, COUNT_SQL, ARGS, rowMapper, 4, 2);

        assertThat(page.getTotalFilteredRecords()).isEqualTo(5);
        verify(jdbcTemplate, never()).queryForObject(anyString(), eq(Integer.class), any(Object[].class));
    }

    @Test
    void emptyFirstPage_givesZeroWithoutACount() {
        stubRows(List.of());

        final Page<String> page = underTest.fetchPage(jdbcTemplate, PAGE_SQL, COUNT_SQL, ARGS, rowMapper, 0, 2);

        assertThat(page.getTotalFilteredRecords()).isZero();
        verify(jdbcTemplate, never()).queryForObject(anyString(), eq(Integer.class), any(Object[].class));
    }

    @Test
    void emptyPageAfterTheLastRow_runsTheCountQuery() {
        stubRows(List.of());
        when(jdbcTemplate.queryForObject(COUNT_SQL, Integer.class, ARGS)).thenReturn(3);

        final Page<String> page = underTest.fetchPage(jdbcTemplate, PAGE_SQL, COUNT_SQL, ARGS, rowMapper, 4, 2);

        assertThat(page.getPageItems()).isEmpty();
        assertThat(page.getTotalFilteredRecords()).isEqualTo(3);
    }

    @Test
    void queryWithoutLimit_givesTheNumberOfRowsWithoutACount() {
        stubRows(List.of("r1", "r2", "r3"));

        final Page<String> page = underTest.fetchPage(jdbcTemplate, PAGE_SQL, COUNT_SQL, ARGS, rowMapper, null, null);

        assertThat(page.getTotalFilteredRecords()).isEqualTo(3);
        verify(jdbcTemplate, never()).queryForObject(anyString(), eq(Integer.class), any(Object[].class));
    }

    private void stubRows(final List<String> rows) {
        when(jdbcTemplate.query(PAGE_SQL, rowMapper, ARGS)).thenReturn(rows);
    }
}
