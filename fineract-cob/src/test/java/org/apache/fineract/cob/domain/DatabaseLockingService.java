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
package org.apache.fineract.cob.domain;

import com.querydsl.core.types.dsl.DateTimePath;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.sql.RelationalPath;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Timestamp;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.springframework.jdbc.core.JdbcTemplate;

class DatabaseLockingService extends AbstractLockingService {

    private final RelationalPath<?> table;
    private final NumberPath<Long> id;

    DatabaseLockingService(final JdbcTemplate jdbcTemplate, final DatabaseSpecificSQLGenerator sqlGenerator,
            final SQLQueryFactory queryFactory, final RelationalPath<?> table, final NumberPath<Long> id, final StringPath owner,
            final NumberPath<Long> version, final DateTimePath<Timestamp> lockPlacedOn) {
        this(jdbcTemplate, sqlGenerator, defaultProperties(0), queryFactory, table, id, owner, version, lockPlacedOn);
    }

    DatabaseLockingService(final JdbcTemplate jdbcTemplate, final DatabaseSpecificSQLGenerator sqlGenerator,
            final FineractProperties fineractProperties, final SQLQueryFactory queryFactory, final RelationalPath<?> table,
            final NumberPath<Long> id, final StringPath owner, final NumberPath<Long> version, final DateTimePath<Timestamp> lockPlacedOn) {
        super(jdbcTemplate, sqlGenerator, fineractProperties, queryFactory, table, id, owner, version, lockPlacedOn);
        this.table = table;
        this.id = id;
    }

    static FineractProperties defaultProperties(final int inClauseParameterSizeLimit) {
        final FineractProperties properties = new FineractProperties();
        final FineractProperties.FineractQueryProperties queryProperties = new FineractProperties.FineractQueryProperties();
        queryProperties.setInClauseParameterSizeLimit(inClauseParameterSizeLimit);
        properties.setQuery(queryProperties);
        return properties;
    }

    @Override
    protected String getTableName() {
        return table.getTableName();
    }

    @Override
    protected String getIdColumnName() {
        return table.getMetadata(id).getName();
    }

    @Override
    protected String getBatchLoanLockInsert() {
        throw new UnsupportedOperationException();
    }
}
