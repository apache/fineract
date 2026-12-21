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

import com.querydsl.core.types.Path;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.RelationalPathBase;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.support.JdbcUtils;

record DdlContext(SQLQueryFactory queries, RelationalPath<Void> table, Configuration configuration) {

    private static final SQLTemplates POSTGRES = PostgreSQLTemplates.builder().quote().build();
    private static final SQLTemplates MYSQL = MySQLTemplates.builder().quote().build();

    DdlContext(final SQLQueryFactory queries, final String name) {
        this(queries, new RelationalPathBase<>(Void.class, name, null, name),
                new Configuration(quotedTemplates(queries.getConfiguration().getTemplates())));
    }

    private static SQLTemplates quotedTemplates(final SQLTemplates templates) {
        return switch (templates) {
            case MySQLTemplates ignored -> MYSQL;
            case PostgreSQLTemplates ignored -> POSTGRES;
            default -> throw new IllegalArgumentException("Unsupported DDL dialect " + templates.getClass().getName());
        };
    }

    <T> Path<T> local(final Path<T> column) {
        if (column instanceof RelationalPath<?> || !(column.getMetadata().getParent() instanceof RelationalPath<?> parent)
                || !table.equals(parent) || !table.getSchemaAndTable().equals(parent.getSchemaAndTable())) {
            throw new IllegalArgumentException("Expected a column of " + table.getTableName());
        }
        return column;
    }

    static <T> void requireSameType(final Path<T> source, final Path<T> target) {
        if (!source.getType().equals(target.getType())) {
            throw new IllegalArgumentException("Incompatible column types for " + source + " and " + target);
        }
    }

    String quote(final String name) {
        final SQLTemplates templates = configuration.getTemplates();
        final String delimiter = templates instanceof MySQLTemplates ? "`" : "\"";
        return templates.quoteIdentifier(name.replace(delimiter, delimiter + delimiter));
    }

    void execute(final String task, final DdlSerializer serializer) {
        final String sql = serializer.toString();
        Statement statement = null;
        try {
            statement = queries.getConnection().createStatement();
            statement.execute(sql);
        } catch (final SQLException failure) {
            final RuntimeException translated = queries.getConfiguration().translate(sql, List.of(), failure);
            throw translated != null ? translated : new UncategorizedSQLException(task, sql, failure);
        } finally {
            JdbcUtils.closeStatement(statement);
        }
    }
}
