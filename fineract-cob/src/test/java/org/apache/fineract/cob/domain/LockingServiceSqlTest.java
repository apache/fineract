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

import static org.apache.fineract.query.QMLoanAccountLocks.mLoanAccountLocks;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class LockingServiceSqlTest {

    private static final List<Long> LOAN_IDS = List.of(10L, 20L, 30L);
    private static final String TABLE_NAME = "test_locks";

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private DatabaseTypeResolver databaseTypeResolver;
    @Mock
    private RoutingDataSource dataSource;
    @Mock
    private FineractProperties fineractProperties;
    @Mock
    private SQLQueryFactory queryFactory;

    private AbstractLockingService underTest;

    @BeforeEach
    void setUp() {
        final DatabaseSpecificSQLGenerator sqlGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver, dataSource);
        underTest = new AbstractLockingService(jdbcTemplate, sqlGenerator, fineractProperties, queryFactory, mLoanAccountLocks,
                mLoanAccountLocks.loanId, mLoanAccountLocks.lockOwner) {

            @Override
            protected String getTableName() {
                return TABLE_NAME;
            }

            @Override
            protected String getBatchLoanLockInsert() {
                return "";
            }

            @Override
            protected String getBatchLoanLockUpgrade() {
                return "";
            }
        };
    }

    @Test
    void findLockIdsByLoanIdInOnMySqlUsesInClauseWithIndividualBindParameters() {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.MYSQL);
        final SQLQuery<Long> query = stubLockLookup(MySQLTemplates.builder().build());

        assertEquals(LOAN_IDS, underTest.findLockIdsByLoanIdIn(LOAN_IDS));

        final SQLBindings bindings = query.getSQL();
        assertTrue(bindings.getSQL().contains("where m_loan_account_locks.loan_id in"));
        assertEquals(LOAN_IDS, bindings.getNullFriendlyBindings());
    }

    @Test
    void findLockIdsByLoanIdInOnPostgresUsesAnyClauseWithArrayBindParameter() {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.POSTGRESQL);
        final SQLQuery<Long> query = stubLockLookup(PostgreSQLTemplates.builder().build());

        assertEquals(LOAN_IDS, underTest.findLockIdsByLoanIdIn(LOAN_IDS));

        final SQLBindings bindings = query.getSQL();
        assertTrue(bindings.getSQL().contains("where m_loan_account_locks.loan_id = ANY (?)"));
        assertEquals(1, bindings.getNullFriendlyBindings().size());
        assertArrayEquals(LOAN_IDS.toArray(Long[]::new), (Long[]) bindings.getNullFriendlyBindings().getFirst());
    }

    private SQLQuery<Long> stubLockLookup(final SQLTemplates templates) {
        final SQLQuery<Long> query = new SQLQuery<Long>(templates) {

            @Override
            public List<Long> fetch() {
                return LOAN_IDS;
            }
        };
        when(queryFactory.select(mLoanAccountLocks.loanId)).thenReturn(query.select(mLoanAccountLocks.loanId));
        return query;
    }

    @Test
    void findLockIdsByLoanIdInAndLockOwnerOnPostgresKeepsSqlShapeAndBindsOwnerAfterIds() {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.POSTGRESQL);
        final SQLBindings batch = lookupByOwner(PostgreSQLTemplates.DEFAULT, LOAN_IDS);
        final List<Long> singleId = List.of(10L);
        final SQLBindings singleton = lookupByOwner(PostgreSQLTemplates.DEFAULT, singleId);

        assertEquals("where m_loan_account_locks.loan_id = ANY (?) and m_loan_account_locks.lock_owner = ?", whereClause(batch));
        assertEquals(batch.getSQL(), singleton.getSQL());
        assertPostgresOwnerBindings(batch, LOAN_IDS);
        assertPostgresOwnerBindings(singleton, singleId);
    }

    @Test
    void findLockIdsByLoanIdInAndLockOwnerOnMySqlBindsEachIdBeforeOwner() {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.MYSQL);
        final SQLBindings batch = lookupByOwner(MySQLTemplates.DEFAULT, LOAN_IDS);
        final SQLBindings singleton = lookupByOwner(MySQLTemplates.DEFAULT, List.of(10L));

        assertEquals("where m_loan_account_locks.loan_id in (?, ?, ?) and m_loan_account_locks.lock_owner = ?", whereClause(batch));
        assertEquals(List.of(10L, 20L, 30L, LockOwner.LOAN_COB_CHUNK_PROCESSING.name()), batch.getNullFriendlyBindings());
        assertEquals("where m_loan_account_locks.loan_id in (?) and m_loan_account_locks.lock_owner = ?", whereClause(singleton));
        assertEquals(List.of(10L, LockOwner.LOAN_COB_CHUNK_PROCESSING.name()), singleton.getNullFriendlyBindings());
    }

    @Test
    void findLockIdsByLoanIdInAndLockOwnerWithNoIdsSkipsQuery() {
        assertTrue(underTest.findLockIdsByLoanIdInAndLockOwner(List.of(), LockOwner.LOAN_COB_CHUNK_PROCESSING).isEmpty());
        verifyNoInteractions(jdbcTemplate, queryFactory);
    }

    private SQLBindings lookupByOwner(final SQLTemplates templates, final List<Long> ids) {
        final SQLQuery<Long> query = stubLockLookup(templates);
        assertEquals(LOAN_IDS, underTest.findLockIdsByLoanIdInAndLockOwner(ids, LockOwner.LOAN_COB_CHUNK_PROCESSING));
        return query.getSQL();
    }

    private static String whereClause(final SQLBindings bindings) {
        final String sql = bindings.getSQL();
        return sql.substring(sql.indexOf("where")).replaceAll("\\s+", " ").trim();
    }

    private static void assertPostgresOwnerBindings(final SQLBindings bindings, final List<Long> ids) {
        final List<Object> parameters = bindings.getNullFriendlyBindings();
        assertEquals(2, parameters.size());
        assertArrayEquals(ids.toArray(Long[]::new), (Long[]) parameters.getFirst());
        assertEquals(LockOwner.LOAN_COB_CHUNK_PROCESSING.name(), parameters.get(1));
    }

    @Test
    void deleteByLoanIdInAndLockOwnerOnMySqlUsesInClauseWithIndividualBindParameters() {
        when(databaseTypeResolver.databaseType()).thenReturn(DatabaseType.MYSQL);

        underTest.deleteByLoanIdInAndLockOwner(LOAN_IDS, LockOwner.LOAN_COB_CHUNK_PROCESSING);

        final ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(sqlCaptor.capture(), eq(10L), eq(20L), eq(30L), eq(LockOwner.LOAN_COB_CHUNK_PROCESSING.name()));
        assertEquals("DELETE FROM " + TABLE_NAME + " WHERE loan_id IN (?,?,?) AND lock_owner = ?", sqlCaptor.getValue());
    }

    @ParameterizedTest
    @MethodSource("emptyLoanIds")
    void findLockIdsByLoanIdInWithNoIdsSkipsQuery(final List<Long> loanIds) {
        assertTrue(underTest.findLockIdsByLoanIdIn(loanIds).isEmpty());
        verifyNoInteractions(jdbcTemplate, queryFactory);
    }

    private static Stream<List<Long>> emptyLoanIds() {
        return Stream.of(Collections.emptyList());
    }
}
