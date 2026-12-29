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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.SQLException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;

class GenericDataServiceImplReportErrorMessageTest {

    private static final String SQL = "select * from no_such_table";
    private static final String MESSAGE_CODE = "error.msg.report.unknown.data.integrity.issue";
    private static final String READABLE_MESSAGE = "The report could not be generated because of a database error.";

    private JdbcTemplate jdbcTemplate;
    private GenericDataServiceImpl service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new GenericDataServiceImpl(jdbcTemplate, mock(RoutingDataSource.class), mock(DatabaseIndependentQueryService.class),
                mock(DatatableKeywordGenerator.class), mock(DatabaseTypeResolver.class), mock(SQLQueryFactory.class));
    }

    @Test
    void failingReportSqlReturnsReadableMessage() {
        when(jdbcTemplate.queryForRowSet(SQL)).thenThrow(badSqlGrammar());

        final PlatformDataIntegrityException exception = assertThrows(PlatformDataIntegrityException.class,
                () -> service.fillGenericResultSet(SQL));

        assertEquals(MESSAGE_CODE, exception.getGlobalisationMessageCode());
        assertEquals(READABLE_MESSAGE, exception.getDefaultUserMessage());
    }

    @Test
    void failingParameterizedReportSqlReturnsReadableMessage() {
        when(jdbcTemplate.queryForRowSet(SQL, 1L)).thenThrow(badSqlGrammar());

        final PlatformDataIntegrityException exception = assertThrows(PlatformDataIntegrityException.class,
                () -> service.fillGenericResultSet(SQL, 1L));

        assertEquals(MESSAGE_CODE, exception.getGlobalisationMessageCode());
        assertEquals(READABLE_MESSAGE, exception.getDefaultUserMessage());
    }

    private static BadSqlGrammarException badSqlGrammar() {
        return new BadSqlGrammarException("StatementCallback", SQL, new SQLException("relation \"no_such_table\" does not exist"));
    }
}
