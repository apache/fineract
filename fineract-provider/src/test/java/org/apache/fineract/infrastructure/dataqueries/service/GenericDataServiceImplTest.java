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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.JdbcJavaType;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.dataqueries.data.GenericResultsetData;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.rowset.SqlRowSet;
import org.springframework.jdbc.support.rowset.SqlRowSetMetaData;

class GenericDataServiceImplTest {

    private static final String SQL = "select date_trunc('day', current_date) as submitted";
    private static final LocalDateTime SUBMITTED = LocalDateTime.of(2026, 9, 28, 0, 0);

    static Stream<Object> timestampWithTimeZoneValues() {
        return Stream.of(Timestamp.valueOf(SUBMITTED), OffsetDateTime.of(SUBMITTED, ZoneOffset.UTC));
    }

    @ParameterizedTest
    @MethodSource("timestampWithTimeZoneValues")
    void timestampWithTimeZoneColumnIsSerializedAsDateTime(final Object jdbcValue) {
        final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        final DatabaseTypeResolver databaseTypeResolver = mock(DatabaseTypeResolver.class);
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.POSTGRESQL);

        final SqlRowSetMetaData metaData = mock(SqlRowSetMetaData.class);
        when(metaData.getColumnCount()).thenReturn(1);
        when(metaData.getColumnLabel(1)).thenReturn("submitted");
        when(metaData.getColumnTypeName(1)).thenReturn("timestamptz");

        final SqlRowSet rowSet = mock(SqlRowSet.class);
        when(rowSet.getMetaData()).thenReturn(metaData);
        when(rowSet.next()).thenReturn(true, false);
        when(rowSet.getObject(1)).thenReturn(jdbcValue);
        when(jdbcTemplate.queryForRowSet(SQL)).thenReturn(rowSet);

        final GenericDataServiceImpl service = new GenericDataServiceImpl(jdbcTemplate, mock(RoutingDataSource.class),
                mock(DatabaseIndependentQueryService.class), mock(DatatableKeywordGenerator.class), databaseTypeResolver);

        final GenericResultsetData result = service.fillGenericResultSet(SQL);

        assertEquals(JdbcJavaType.TIMESTAMP_WITH_TIMEZONE, result.getColumnHeaders().get(0).getColumnType());
        assertEquals(SUBMITTED, result.getData().get(0).getRow().get(0));
        assertTrue(service.generateJsonFromGenericResultsetData(result).contains("\"submitted\": [2026,9,28,0,0,0,0]"));
    }
}
