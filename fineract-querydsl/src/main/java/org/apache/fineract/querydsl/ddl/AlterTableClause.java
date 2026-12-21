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

import static com.querydsl.core.types.ExpressionUtils.template;

import com.querydsl.core.types.Path;
import com.querydsl.core.types.TemplateExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.sql.ColumnMetadata;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLQueryFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class AlterTableClause {

    private final DdlContext ddl;
    private final List<TemplateExpression<Action>> renames = new ArrayList<>();
    private final List<TemplateExpression<Action>> actions = new ArrayList<>();
    private final List<TemplateExpression<Action>> constraints = new ArrayList<>();

    public AlterTableClause(final SQLQueryFactory queries, final String name) {
        this.ddl = new DdlContext(queries, name);
    }

    public record ConstraintName(String value) {
    }

    public record IndexName(String value) {
    }

    public record ColumnName(String value) {
    }

    private interface Action {}

    private interface ColumnDefinition {}

    public String table() {
        return ddl.table().getTableName();
    }

    public <T extends Number & Comparable<?>> NumberPath<T> numberPath(final Class<T> type, final String name) {
        return Expressions.numberPath(type, ddl.table(), name);
    }

    public <T> Path<T> path(final Class<T> type, final String name) {
        return Expressions.path(type, ddl.table(), name);
    }

    public <T> Column<T> column(final String name, final Column.Type<T> type) {
        return Column.of(path(type.javaType(), name), type);
    }

    public AlterTableClause addColumn(final Column<?> column, final ColumnName after) {
        actions.add(template(Action.class, "ADD {0}", columnDefinition(column, after)));
        return this;
    }

    public AlterTableClause dropColumn(final ColumnName column) {
        actions.add(template(Action.class, "DROP COLUMN {0s}", ddl.quote(column.value())));
        return this;
    }

    public <T> AlterTableClause renameColumn(final Path<T> source, final Path<T> target) {
        DdlContext.requireSameType(source, target);
        renames.add(template(Action.class, "RENAME COLUMN {0} TO {1}", ddl.local(source), ddl.local(target)));
        return this;
    }

    public <T> AlterTableClause changeColumn(final Path<T> previous, final Column<T> column) {
        return changeColumn(previous, column, null);
    }

    public <T> AlterTableClause changeColumn(final Path<T> previous, final Column<T> column, final ColumnName after) {
        DdlContext.requireSameType(previous, column.path());
        actions.add(template(Action.class, "CHANGE {0} {1}", ddl.local(previous), columnDefinition(column, after)));
        return this;
    }

    public AlterTableClause modifyColumn(final Column<?> column, final ColumnName after) {
        actions.add(template(Action.class, "MODIFY {0}", columnDefinition(column, after)));
        return this;
    }

    public AlterTableClause alterColumnType(final Column<?> column) {
        actions.add(template(Action.class, "ALTER COLUMN {0} TYPE {1s}", ddl.local(column.path()), column.sqlType()));
        return this;
    }

    public AlterTableClause setNotNull(final Path<?> column) {
        actions.add(template(Action.class, "ALTER COLUMN {0} SET NOT NULL", ddl.local(column)));
        return this;
    }

    public AlterTableClause dropNotNull(final Path<?> column) {
        actions.add(template(Action.class, "ALTER COLUMN {0} DROP NOT NULL", ddl.local(column)));
        return this;
    }

    public AlterTableClause addKey(final IndexName name, final Path<?> column) {
        actions.add(template(Action.class, "ADD KEY {0s} ({1})", ddl.quote(name.value()), ddl.local(column)));
        return this;
    }

    public AlterTableClause dropKey(final IndexName name) {
        actions.add(template(Action.class, "DROP KEY {0s}", ddl.quote(name.value())));
        return this;
    }

    public AlterTableClause dropIndex(final IndexName name) {
        actions.add(template(Action.class, "DROP INDEX {0s}", ddl.quote(name.value())));
        return this;
    }

    public AlterTableClause addUniqueConstraint(final ConstraintName name, final Path<?> column) {
        constraints.add(template(Action.class, "ADD CONSTRAINT {0s} UNIQUE ({1})", ddl.quote(name.value()), ddl.local(column)));
        return this;
    }

    public <T> AlterTableClause addForeignKey(final ConstraintName name, final Path<T> column, final Path<T> reference) {
        DdlContext.requireSameType(column, reference);
        if (reference instanceof RelationalPath<?> || !(reference.getMetadata().getParent() instanceof RelationalPath<?> target)) {
            throw new IllegalArgumentException("Missing referenced table for " + reference);
        }
        final String referencedColumn = ddl.configuration().getColumnOverride(target.getSchemaAndTable(),
                ColumnMetadata.getName(reference));
        constraints.add(template(Action.class, "ADD CONSTRAINT {0s} FOREIGN KEY ({1}) REFERENCES {2} ({3s})", ddl.quote(name.value()),
                ddl.local(column), target, ddl.quote(referencedColumn)));
        return this;
    }

    public AlterTableClause dropForeignKey(final ConstraintName name) {
        actions.add(dropForeignKeyAction(name));
        return this;
    }

    public AlterTableClause dropForeignKeyAfterColumns(final ConstraintName name) {
        constraints.add(dropForeignKeyAction(name));
        return this;
    }

    private TemplateExpression<Action> dropForeignKeyAction(final ConstraintName name) {
        return template(Action.class, "DROP FOREIGN KEY {0s}", ddl.quote(name.value()));
    }

    public AlterTableClause dropConstraint(final ConstraintName name) {
        constraints.add(template(Action.class, "DROP CONSTRAINT {0s}", ddl.quote(name.value())));
        return this;
    }

    public boolean execute() {
        final boolean hasChanges = !actions.isEmpty() || !constraints.isEmpty();
        if (renames.isEmpty() && !hasChanges) {
            return false;
        }
        final DdlSerializer serializer = new DdlSerializer(ddl);
        for (final TemplateExpression<Action> rename : renames) {
            serializer.handle("ALTER TABLE {0} {1}; ", ddl.table(), rename);
        }
        if (hasChanges) {
            serializer.handle("ALTER TABLE {0} ", ddl.table());
            serializer.handle(", ", Stream.concat(actions.stream(), constraints.stream()).toList());
        }
        ddl.execute("ALTER TABLE", serializer);
        renames.clear();
        actions.clear();
        constraints.clear();
        return true;
    }

    private TemplateExpression<ColumnDefinition> columnDefinition(final Column<?> column, final ColumnName after) {
        final String nullability = column.metadata().isNullable() ? "DEFAULT NULL" : "NOT NULL";
        final TemplateExpression<ColumnDefinition> definition = template(ColumnDefinition.class, "{0} {1s} {2s}", ddl.local(column.path()),
                column.sqlType(), nullability);
        return after == null ? definition : template(ColumnDefinition.class, "{0} AFTER {1s}", definition, ddl.quote(after.value()));
    }
}
