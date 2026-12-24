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
package org.apache.fineract.querydsl.ddl;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.spring.SpringExceptionTranslator;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.UncategorizedSQLException;

class DropTableClauseTest {

    private final Connection connection = mock(Connection.class);
    private final Statement statement = mock(Statement.class);

    private DropTableClause drop(final SQLTemplates templates, final String table) throws SQLException {
        when(connection.createStatement()).thenReturn(statement);
        final Configuration configuration = new Configuration(templates);
        configuration.setExceptionTranslator(new SpringExceptionTranslator());
        return new DropTableClause(new SQLQueryFactory(configuration, () -> connection), table);
    }

    @Test
    void quotesTheEntirePostgreSqlIdentifier() throws SQLException {
        drop(PostgreSQLTemplates.DEFAULT, "Order \"History\"").execute();

        verify(statement).execute("DROP TABLE \"Order \"\"History\"\"\"");
        verify(statement).close();
        verifyNoMoreInteractions(statement);
        verify(connection, never()).close();
    }

    @Test
    void propagatesConstraintFailuresAndClosesOnlyTheStatement() throws SQLException {
        final DropTableClause clause = drop(MySQLTemplates.DEFAULT, "order`items");
        final SQLException failure = new SQLException("Referenced table", "23000");
        when(statement.execute("DROP TABLE `order``items`")).thenThrow(failure);

        final DataIntegrityViolationException error = assertThrows(DataIntegrityViolationException.class, clause::execute);
        assertSame(failure, error.getCause());
        verify(statement).close();
        verify(connection, never()).close();
    }

    @Test
    void retainsTheCauseWhenTheTranslatorCannotClassifyTheFailure() throws SQLException {
        final DropTableClause clause = drop(MySQLTemplates.DEFAULT, "order");
        final SQLException failure = new SQLException("Unknown SQL state");
        when(statement.execute("DROP TABLE `order`")).thenThrow(failure);

        final UncategorizedSQLException error = assertThrows(UncategorizedSQLException.class, clause::execute);
        assertSame(failure, error.getSQLException());
        verify(statement).close();
    }
}
