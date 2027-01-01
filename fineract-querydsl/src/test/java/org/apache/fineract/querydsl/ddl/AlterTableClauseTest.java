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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.core.types.Path;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.spring.SpringExceptionTranslator;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import org.apache.fineract.querydsl.ddl.AlterTableClause.ColumnName;
import org.apache.fineract.querydsl.ddl.AlterTableClause.ConstraintName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.UncategorizedSQLException;

class AlterTableClauseTest {

    private static SQLQueryFactory queries(final SQLTemplates templates) {
        return new SQLQueryFactory(templates, () -> {
            throw new AssertionError("Unexpected connection request");
        });
    }

    @Test
    void rejectsAnIncompatibleRuntimePathType() {
        final Path<Number> path = Expressions.path(Integer.class, "amount");
        final Column.Type<Number> type = new Column.Type<>(Number.class, (precision, scale) -> "NUMERIC");
        assertThrows(IllegalArgumentException.class, () -> Column.of(path, type));
    }

    @Test
    void rejectsAColumnFromAnotherTableBeforeOpeningAConnection() {
        final SQLQueryFactory factory = queries(MySQLTemplates.DEFAULT);
        final AlterTableClause orders = new AlterTableClause(factory, "orders");
        final AlterTableClause customers = new AlterTableClause(factory, "customers");
        final Path<String> name = customers.path(String.class, "name");
        assertThrows(IllegalArgumentException.class, () -> orders.setNotNull(name));
    }

    @Test
    void rejectsAColumnFromAnotherTableWithTheSameAlias() {
        final AlterTableClause alter = new AlterTableClause(queries(PostgreSQLTemplates.DEFAULT), "orders");
        final RelationalPathBase<Void> customers = new RelationalPathBase<>(Void.class, "orders", null, "customers");
        final Path<String> name = Expressions.path(String.class, customers, "name");
        assertThrows(IllegalArgumentException.class, () -> alter.setNotNull(name));
    }

    @Test
    void rejectsATableInPlaceOfAColumn() {
        final AlterTableClause alter = new AlterTableClause(queries(MySQLTemplates.DEFAULT), "orders");
        final RelationalPathBase<Void> table = new RelationalPathBase<>(Void.class, "orders", null, "orders");
        assertThrows(IllegalArgumentException.class, () -> alter.setNotNull(table));
    }

    @Test
    void rejectsIncompatibleRenamePathsWithTheSameDeclaredType() {
        final AlterTableClause alter = new AlterTableClause(queries(PostgreSQLTemplates.DEFAULT), "orders");
        final Path<?> table = alter.path(Integer.class, "quantity").getMetadata().getParent();
        final Path<Number> source = Expressions.path(Integer.class, table, "quantity");
        final Path<Number> target = Expressions.path(Long.class, table, "count");
        assertThrows(IllegalArgumentException.class, () -> alter.renameColumn(source, target));
    }

    @Test
    void rejectsIncompatibleForeignKeyPathsWithTheSameDeclaredType() {
        final AlterTableClause alter = new AlterTableClause(queries(MySQLTemplates.DEFAULT), "orders");
        final Path<?> table = alter.path(Integer.class, "customer_id").getMetadata().getParent();
        final Path<Number> column = Expressions.path(Integer.class, table, "customer_id");
        final RelationalPathBase<Void> customers = new RelationalPathBase<>(Void.class, "customers", null, "customers");
        final Path<Number> reference = Expressions.path(Long.class, customers, "id");
        final ConstraintName name = new ConstraintName("fk_customer");
        assertThrows(IllegalArgumentException.class, () -> alter.addForeignKey(name, column, reference));
    }

    @Test
    void distinguishesAnExplicitNegativeSizeFromAnUnspecifiedSize() {
        final AlterTableClause alter = new AlterTableClause(queries(MySQLTemplates.DEFAULT), "orders");
        final Column.Type<Integer> type = new Column.Type<>(Integer.class,
                (precision, scale) -> precision == null ? "INTEGER" : "INTEGER(" + precision + ")");
        final Column<Integer> column = alter.column("quantity", type);
        assertEquals("INTEGER", column.sqlType());
        assertEquals("INTEGER(-1)", column.size(-1).notNull().sqlType());
    }

    @Test
    void keepsTheTenantTemplatesUnchangedWhenQuotingIdentifiers() {
        final SQLQueryFactory factory = queries(PostgreSQLTemplates.DEFAULT);
        final DdlContext ddl = new DdlContext(factory, "orders");
        assertEquals("\"orders\"", ddl.quote("orders"));
        assertEquals("\"a\"\"b\"", ddl.quote("a\"b"));
        assertEquals("dt_amount", factory.getConfiguration().getTemplates().quoteIdentifier("dt_amount"));
    }

    @Test
    void skipsEmptyStatementsWithoutOpeningAConnection() {
        final AlterTableClause alter = new AlterTableClause(queries(MySQLTemplates.DEFAULT), "orders");
        assertFalse(alter.execute());
    }

    @Test
    void executesRenamesAndGroupedChangesInOnePostgreSqlCall() throws SQLException {
        final Connection connection = mock(Connection.class);
        final Statement statement = mock(Statement.class);
        when(connection.createStatement()).thenReturn(statement).thenThrow(new AssertionError("Unexpected second statement"));
        final AlterTableClause alter = new AlterTableClause(new SQLQueryFactory(PostgreSQLTemplates.DEFAULT, () -> connection), "orders");
        final Path<String> details = alter.path(String.class, "details");
        final Path<Integer> count = alter.path(Integer.class, "count");
        alter.renameColumn(alter.path(String.class, "note"), details).setNotNull(details)
                .renameColumn(alter.path(Integer.class, "quantity"), count).dropNotNull(count);

        assertTrue(alter.execute());
        assertFalse(alter.execute());
        verify(connection, never()).close();
        verify(statement).execute("""
                ALTER TABLE "orders" RENAME COLUMN "note" TO "details"; \
                ALTER TABLE "orders" RENAME COLUMN "quantity" TO "count"; \
                ALTER TABLE "orders" ALTER COLUMN "details" SET NOT NULL, ALTER COLUMN "count" DROP NOT NULL""");
        verify(statement).close();
        verifyNoMoreInteractions(statement);
    }

    @Test
    void keepsSuccessfulChangesWhenClosingTheStatementFails() throws SQLException {
        final Connection connection = mock(Connection.class);
        final Statement statement = mock(Statement.class);
        when(connection.createStatement()).thenReturn(statement);
        doThrow(new SQLException("Close failed")).when(statement).close();
        final AlterTableClause alter = new AlterTableClause(new SQLQueryFactory(MySQLTemplates.DEFAULT, () -> connection), "orders");
        alter.dropColumn(new ColumnName("obsolete"));

        assertTrue(alter.execute());
        assertFalse(alter.execute());
        verify(statement).execute("ALTER TABLE `orders` DROP COLUMN `obsolete`");
        verify(statement).close();
        verify(connection, never()).close();
    }

    @Test
    void preservesAnUntranslatedFailureAndClosesOnlyTheStatement() throws SQLException {
        final Connection connection = mock(Connection.class);
        final Statement statement = mock(Statement.class);
        final String sql = "ALTER TABLE `orders` DROP COLUMN `old``name`";
        final SQLException failure = new SQLException("Unknown SQL state");
        when(connection.createStatement()).thenReturn(statement);
        when(statement.execute(sql)).thenThrow(failure);
        doThrow(new SQLException("Close failed")).when(statement).close();
        final Configuration configuration = new Configuration(MySQLTemplates.DEFAULT);
        configuration.setExceptionTranslator(new SpringExceptionTranslator());
        final AlterTableClause alter = new AlterTableClause(new SQLQueryFactory(configuration, () -> connection), "orders");
        alter.dropColumn(new ColumnName("old`name"));

        final UncategorizedSQLException error = assertThrows(UncategorizedSQLException.class, alter::execute);
        assertSame(failure, error.getSQLException());
        assertEquals(sql, error.getSql());
        verify(statement).close();
        verify(connection, never()).close();
    }
}
