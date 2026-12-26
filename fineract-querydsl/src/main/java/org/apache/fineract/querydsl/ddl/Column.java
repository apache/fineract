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
import com.querydsl.sql.ColumnMetadata;
import java.util.function.BiFunction;

public record Column<T>(Path<T> path, Column.Type<T> type, ColumnMetadata metadata, boolean sizeSpecified) {

    public record Type<T>(Class<T> javaType, BiFunction<Integer, Integer, String> formatter) {
    }

    public Column {
        if (!path.getType().equals(type.javaType())) {
            throw new IllegalArgumentException("Incompatible column type for " + path);
        }
    }

    public static <T> Column<T> of(final Path<T> path, final Type<T> type) {
        final ColumnMetadata metadata = ColumnMetadata.getColumnMetadata(path);
        return new Column<>(path, type, metadata, metadata.hasSize());
    }

    public Column<T> size(final int size) {
        return new Column<>(path, type, metadata.withSize(size), true);
    }

    public Column<T> size(final int precision, final int scale) {
        return new Column<>(path, type, metadata.withSize(precision).withDigits(scale), true);
    }

    public Column<T> notNull() {
        return new Column<>(path, type, metadata.notNull(), sizeSpecified);
    }

    String sqlType() {
        final Integer size = sizeSpecified ? metadata.getSize() : null;
        return type.formatter().apply(size, metadata.hasDigits() ? metadata.getDigits() : null);
    }
}
