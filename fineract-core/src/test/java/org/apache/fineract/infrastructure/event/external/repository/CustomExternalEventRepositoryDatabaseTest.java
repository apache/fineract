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
import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBaseListener;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLListenerContext;
import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class CustomExternalEventRepositoryDatabaseTest extends QuerydslDatabaseTest {

    private static final String EVENT_TYPE = "CustomExternalEventRepositoryDatabaseTestEvent";
    private static final OffsetDateTime SENT_AT = OffsetDateTime.of(2026, 1, 15, 10, 30, 0, 0, ZoneOffset.UTC);
    private static final Timestamp CREATED_AT = Timestamp.valueOf("2026-01-15 09:00:00");
    private static final long MISSING_ID = Long.MAX_VALUE - 1;

    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    private CustomExternalEventRepositoryImpl underTest;
    private List<Long> eventIds;

    @BeforeEach
    void insertEvents() {
        final boolean postgresql = queryFactory.getConfiguration().getTemplates() instanceof PostgreSQLTemplates;
        final DatabaseTypeResolver resolver = new DatabaseTypeResolver(null) {

            @Override
            public DatabaseType databaseType() {
                return postgresql ? DatabaseType.POSTGRESQL : DatabaseType.MYSQL;
            }
        };
        underTest = new CustomExternalEventRepositoryImpl(queryFactory, new DatabaseSpecificSQLGenerator(resolver, null));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (int i = 0; i < 4; i++) {
                queryFactory.insert(mExternalEvent).set(mExternalEvent.type, EVENT_TYPE).set(mExternalEvent.category, "test")
                        .set(mExternalEvent.schema, "test").set(mExternalEvent.data, new byte[] { 1 })
                        .set(mExternalEvent.idempotencyKey, UUID.randomUUID().toString()).set(mExternalEvent.status, "TO_BE_SENT")
                        .set(mExternalEvent.createdAt, CREATED_AT).set(mExternalEvent.businessDate, Date.valueOf("2026-01-15")).execute();
            }
            eventIds = new ArrayList<>(queryFactory.select(mExternalEvent.id).from(mExternalEvent).where(mExternalEvent.type.eq(EVENT_TYPE))
                    .orderBy(mExternalEvent.id.asc()).fetch());
        });
    }

    @AfterEach
    void deleteEvents() {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> queryFactory.delete(mExternalEvent).where(mExternalEvent.type.eq(EVENT_TYPE)).execute());
    }

    @Test
    void marksOnlyTheRequestedEventsAsSent() {
        final List<Long> requested = List.of(eventIds.get(0), eventIds.get(2), MISSING_ID);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> underTest.markEventsSent(requested, SENT_AT));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(idsWithStatus("SENT")).containsExactlyInAnyOrder(eventIds.get(0), eventIds.get(2));
            assertThat(idsWithStatus("TO_BE_SENT")).containsExactlyInAnyOrder(eventIds.get(1), eventIds.get(3));
            assertThat(sentAtOf(eventIds.get(0), eventIds.get(2))).containsOnly(Timestamp.from(SENT_AT.toInstant()));
            assertThat(sentAtOf(eventIds.get(1), eventIds.get(3))).containsOnlyNulls();
        });
    }

    @Test
    void marksOnlyTheRequestedEventAsFailed() {
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> underTest.markEventFailed(eventIds.get(1), "RecordTooLargeException: too large"));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(idsWithStatus("FAILED")).containsExactly(eventIds.get(1));
            assertThat(idsWithStatus("TO_BE_SENT")).containsExactlyInAnyOrder(eventIds.get(0), eventIds.get(2), eventIds.get(3));
            assertThat(queryFactory.select(mExternalEvent.id).from(mExternalEvent)
                    .where(mExternalEvent.id.in(eventIds), mExternalEvent.errorMessage.eq("RecordTooLargeException: too large")).fetch())
                    .containsExactly(eventIds.get(1));
            assertThat(sentAtOf(eventIds.get(1))).containsOnlyNulls();
        });
    }

    @Test
    void joinsTheSurroundingTransaction() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            underTest.markEventsSent(eventIds, SENT_AT);
            assertThat(idsWithStatus("SENT")).containsExactlyInAnyOrderElementsOf(eventIds);
            status.setRollbackOnly();
        });

        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> assertThat(idsWithStatus("TO_BE_SENT")).containsExactlyInAnyOrderElementsOf(eventIds));
    }

    @Test
    void rendersOneStatementPerDialectAndSkipsEmptyInput() {
        final List<SQLBindings> updates = new ArrayList<>();
        final SQLBaseListener listener = new SQLBaseListener() {

            @Override
            public void executed(final SQLListenerContext context) {
                updates.add(context.getSQLBindings());
            }
        };
        queryFactory.getConfiguration().addListener(listener);
        try {
            underTest.markEventsSent(null, SENT_AT);
            underTest.markEventsSent(List.of(), SENT_AT);
            assertThat(updates).isEmpty();
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                underTest.markEventsSent(List.of(MISSING_ID), SENT_AT);
                underTest.markEventsSent(List.of(MISSING_ID, MISSING_ID - 1), SENT_AT);
            });
        } finally {
            queryFactory.getConfiguration().getListeners().getListeners().remove(listener);
        }

        assertThat(updates).hasSize(2);
        final String single = normalized(updates.getFirst());
        final String multiple = normalized(updates.getLast());
        if (queryFactory.getConfiguration().getTemplates() instanceof PostgreSQLTemplates) {
            assertThat(single).isEqualTo(multiple).contains("id = any (?)");
            assertThat((Long[]) updates.getLast().getNullFriendlyBindings().getLast()).containsExactly(MISSING_ID, MISSING_ID - 1);
        } else {
            assertThat(single).contains("id in (?)");
            assertThat(multiple).contains("id in (?,?)");
        }
    }

    private String normalized(final SQLBindings bindings) {
        final String sql = bindings.getSQL().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").replace(", ", ",").trim();
        assertThat(sql).startsWith("update m_external_event set ").contains("status = ?").contains("sent_at = ?");
        return sql;
    }

    private List<Long> idsWithStatus(final String status) {
        return queryFactory.select(mExternalEvent.id).from(mExternalEvent)
                .where(mExternalEvent.id.in(eventIds), mExternalEvent.status.eq(status)).fetch();
    }

    private List<Timestamp> sentAtOf(final Long... ids) {
        return queryFactory.select(mExternalEvent.sentAt).from(mExternalEvent).where(mExternalEvent.id.in(ids)).fetch();
    }
}
