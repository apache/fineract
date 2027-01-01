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
package org.apache.fineract.infrastructure.event.external.repository;

import static org.apache.fineract.query.QMExternalEvent.mExternalEvent;

import com.querydsl.core.types.Ops;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class CustomExternalEventRepositoryImpl implements CustomExternalEventRepository {

    private final SQLQueryFactory queryFactory;
    private final DatabaseSpecificSQLGenerator sqlGenerator;

    @Override
    @Transactional
    public void markEventsSent(final List<Long> ids, final OffsetDateTime sentAt) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        queryFactory.update(mExternalEvent).set(mExternalEvent.status, "SENT")
                .set(mExternalEvent.sentAt, Timestamp.from(sentAt.toInstant())).where(idPredicate(ids)).execute();
    }

    @Override
    @Transactional
    public void markEventFailed(final Long id, final String errorMessage) {
        queryFactory.update(mExternalEvent).set(mExternalEvent.status, "FAILED").set(mExternalEvent.errorMessage, errorMessage)
                .where(mExternalEvent.id.eq(id)).execute();
    }

    private BooleanExpression idPredicate(final List<Long> ids) {
        // PostgreSQL uses ANY with one array parameter, so the query stays the same for any number of IDs
        // and can reuse its execution plan. MySQL and MariaDB use IN with a separate parameter for each ID.
        // The switch keeps this difference. Using id.in(ids) would use IN for both.
        return switch (sqlGenerator.getDialect()) {
            case POSTGRESQL ->
                Expressions.booleanTemplate("{0} = ANY ({1})", mExternalEvent.id, Expressions.constant(ids.toArray(Long[]::new)));
            case MYSQL -> Expressions.booleanOperation(Ops.IN, mExternalEvent.id, Expressions.constant(ids));
        };
    }
}
