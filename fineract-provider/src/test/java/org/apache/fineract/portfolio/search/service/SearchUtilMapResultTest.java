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
package org.apache.fineract.portfolio.search.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.security.service.SqlValidator;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.support.rowset.SqlRowSet;

class SearchUtilMapResultTest {

    private final SearchUtil searchUtil = new SearchUtil(mock(SqlValidator.class));

    @Test
    void mapResultWritesTheSameJsonAsTheJsonObjectResult() throws Exception {
        List<String> columns = List.of("c", "i", "l", "d", "bd", "b", "ldt", "ts", "ld", "sd", "s", "n");
        SqlRowSet rowSet = mock(SqlRowSet.class);
        Object[] values = { 'x', 5, 7L, 1.5d, new BigDecimal("12.50"), Boolean.TRUE, LocalDateTime.of(2024, 3, 5, 10, 15, 30),
                Timestamp.valueOf(LocalDateTime.of(2024, 3, 5, 10, 15, 30)), LocalDate.of(2024, 3, 5), java.sql.Date.valueOf("2024-03-05"),
                "abc", null };
        for (int i = 0; i < columns.size(); i++) {
            when(rowSet.getObject(columns.get(i))).thenReturn(values[i]);
        }

        List<JsonObject> jsonRows = new ArrayList<>();
        searchUtil.extractJsonResult(rowSet, columns, columns, jsonRows);
        List<Map<String, Object>> mapRows = new ArrayList<>();
        searchUtil.extractMapResult(rowSet, columns, columns, mapRows);

        assertThat(mapRows).hasSize(1);
        assertThat(mapRows.get(0)).doesNotContainKey("n");
        assertThat(new ObjectMapper().writeValueAsString(mapRows)).isEqualTo(new Gson().toJson(jsonRows));
    }

    @Test
    void rowWithoutValuesIsDroppedByBoth() {
        List<String> columns = List.of("a");
        SqlRowSet rowSet = mock(SqlRowSet.class);
        when(rowSet.getObject("a")).thenReturn(null);

        List<JsonObject> jsonRows = new ArrayList<>();
        searchUtil.extractJsonResult(rowSet, columns, columns, jsonRows);
        List<Map<String, Object>> mapRows = new ArrayList<>();
        searchUtil.extractMapResult(rowSet, columns, columns, mapRows);

        assertThat(jsonRows).isEmpty();
        assertThat(mapRows).isEmpty();
    }
}
