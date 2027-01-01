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

public abstract sealed class TableClause permits AlterTableClause, CreateTableClause {

    final DdlContext ddl;

    TableClause(final SQLQueryFactory queries, final String name) {
        this.ddl = new DdlContext(queries, name);
    }

    public record ConstraintName(String value) {
    }

    public record IndexName(String value) {
    }

    interface Definition {}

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

    final TemplateExpression<Definition> columnDefinition(final Column<?> column) {
        final String nullability = column.metadata().isNullable() ? "DEFAULT NULL" : "NOT NULL";
        return template(Definition.class, "{0} {1s} {2s}", ddl.local(column.path()), column.sqlType(), nullability);
    }

    abstract void addConstraint(TemplateExpression<Definition> constraint);

    public TableClause addUniqueConstraint(final ConstraintName name, final Path<?> column) {
        addConstraint(template(Definition.class, "CONSTRAINT {0s} UNIQUE ({1})", ddl.quote(name.value()), ddl.local(column)));
        return this;
    }

    public <T> TableClause addForeignKey(final ConstraintName name, final Path<T> column, final Path<T> reference) {
        DdlContext.requireSameType(column, reference);
        if (reference instanceof RelationalPath<?> || !(reference.getMetadata().getParent() instanceof RelationalPath<?> target)) {
            throw new IllegalArgumentException("Missing referenced table for " + reference);
        }
        final String referencedColumn = ddl.configuration().getColumnOverride(target.getSchemaAndTable(),
                ColumnMetadata.getName(reference));
        addConstraint(template(Definition.class, "CONSTRAINT {0s} FOREIGN KEY ({1}) REFERENCES {2} ({3s})", ddl.quote(name.value()),
                ddl.local(column), target, ddl.quote(referencedColumn)));
        return this;
    }
}
