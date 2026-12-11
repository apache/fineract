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
package org.apache.fineract.portfolio.client.domain.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

@ExtendWith(MockitoExtension.class)
class PostgreSQLClientTextSearchTest {

    private static final String HEAD_OFFICE = ".";
    private static final String BRANCH_OFFICE = ".2.";

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;

    private PostgreSQLClientTextSearch underTest;

    @BeforeEach
    void setUp() {
        underTest = new PostgreSQLClientTextSearch(jdbcTemplate);
    }

    @Test
    void supportsATextOfAtLeastThreeCharactersAndAKnownSort() {
        Pageable bySortedName = PageRequest.of(0, 10, Sort.by("displayName").ascending().and(Sort.by("id")));

        assertThat(underTest.supports("abc", PageRequest.of(0, 10))).isTrue();
        assertThat(underTest.supports("abc", bySortedName)).isTrue();
        assertThat(underTest.supports("ab", PageRequest.of(0, 10))).isFalse();
        assertThat(underTest.supports("", PageRequest.of(0, 10))).isFalse();
        assertThat(underTest.supports(null, PageRequest.of(0, 10))).isFalse();
        assertThat(underTest.supports("abc", PageRequest.of(0, 10, Sort.by("office")))).isFalse();
    }

    @Test
    void orderByUsesOnlyTheKnownColumns() {
        assertThat(PostgreSQLClientTextSearch.SortColumns.of(Sort.unsorted()).orderBySql()).isEqualTo("id DESC");
        assertThat(PostgreSQLClientTextSearch.SortColumns.of(Sort.by(Sort.Order.desc("accountNumber"), Sort.Order.asc("id"))).orderBySql())
                .isEqualTo("account_no DESC, id ASC");
        assertThatThrownBy(() -> PostgreSQLClientTextSearch.SortColumns.of(Sort.by("id; DROP TABLE m_client")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void headOfficeSearchHasNoOfficeFilterAndCountsBothParts() {
        SearchedClient client = searchedClient(7L);
        when(jdbcTemplate.query(anyString(), any(MapSqlParameterSource.class), ArgumentMatchers.<RowMapper<SearchedClient>>any()))
                .thenReturn(List.of(client));
        when(jdbcTemplate.queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Long.class))).thenReturn(25L);

        Page<SearchedClient> page = underTest.search("ABC", PageRequest.of(1, 1), HEAD_OFFICE, List.of());

        assertThat(page.getContent()).containsExactly(client);
        assertThat(page.getTotalElements()).isEqualTo(25L);

        ArgumentCaptor<String> pageSql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<MapSqlParameterSource> parameters = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbcTemplate).query(pageSql.capture(), parameters.capture(), ArgumentMatchers.<RowMapper<SearchedClient>>any());
        assertThat(pageSql.getValue()).doesNotContain("hierarchy").doesNotContain("status_enum IN").contains(" UNION ALL ")
                .contains("NOT COALESCE(").endsWith(" ORDER BY id DESC LIMIT :limit OFFSET :offset");
        assertThat(parameters.getValue().getValue("text")).isEqualTo("%abc%");
        assertThat(parameters.getValue().getValue("limit")).isEqualTo(1);
        assertThat(parameters.getValue().getValue("offset")).isEqualTo(1L);

        ArgumentCaptor<String> countSql = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).queryForObject(countSql.capture(), any(MapSqlParameterSource.class), eq(Long.class));
        assertThat(countSql.getValue()).startsWith("SELECT (SELECT COUNT(c.id) FROM m_client c WHERE (LOWER(c.account_no)")
                .contains(") + (SELECT COUNT(c.id) FROM m_client c WHERE c.id IN (SELECT i.client_id FROM m_client_identifier i")
                .doesNotContain("m_office");
    }

    @Test
    void branchOfficeSearchFiltersByOfficeAndStatus() {
        when(jdbcTemplate.query(anyString(), any(MapSqlParameterSource.class), ArgumentMatchers.<RowMapper<SearchedClient>>any())).thenReturn(List.of());

        Page<SearchedClient> page = underTest.search("abc", PageRequest.of(0, 10), BRANCH_OFFICE,
                List.of(ClientStatus.ACTIVE, ClientStatus.CLOSED));

        // An empty first page gives the total, thus the count does not run.
        assertThat(page.getTotalElements()).isZero();
        verify(jdbcTemplate, never()).queryForObject(anyString(), any(MapSqlParameterSource.class), eq(Long.class));

        ArgumentCaptor<String> pageSql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<MapSqlParameterSource> parameters = ArgumentCaptor.forClass(MapSqlParameterSource.class);
        verify(jdbcTemplate).query(pageSql.capture(), parameters.capture(), ArgumentMatchers.<RowMapper<SearchedClient>>any());
        assertThat(pageSql.getValue()).contains("WHERE o.hierarchy LIKE :hierarchy AND c.status_enum IN (:statuses) AND (LOWER(");
        assertThat(parameters.getValue().getValue("hierarchy")).isEqualTo(".2.%");
        assertThat(parameters.getValue().getValue("statuses")).isEqualTo(List.of(300, 600));
    }

    private static SearchedClient searchedClient(Long id) {
        return new SearchedClient(id, "Client " + id, null, "000000007", 1L, "Head Office", null, 300, null, null);
    }
}
