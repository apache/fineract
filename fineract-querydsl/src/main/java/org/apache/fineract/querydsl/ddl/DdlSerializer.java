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
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLSerializer;

final class DdlSerializer extends SQLSerializer {

    private final DdlContext ddl;

    DdlSerializer(final DdlContext ddl) {
        super(ddl.configuration());
        this.ddl = ddl;
    }

    @Override
    public Void visit(final Path<?> path, final Void context) {
        if (path instanceof RelationalPath<?> relation) {
            append(ddl.quote(getSchemaAndTable(relation).getTable()));
        } else {
            append(ddl.quote(ColumnMetadata.getName(path)));
        }
        return null;
    }
}
