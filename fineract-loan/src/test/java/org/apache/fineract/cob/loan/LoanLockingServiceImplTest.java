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
package org.apache.fineract.cob.loan;

import static org.apache.fineract.query.QMLoanAccountLocks.mLoanAccountLocks;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.querydsl.sql.Configuration;
import com.querydsl.sql.MySQLTemplates;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.SQLTemplates;
import com.querydsl.sql.dml.SQLUpdateClause;
import java.sql.Connection;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.apache.fineract.cob.domain.LockOwner;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class LoanLockingServiceImplTest {

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private DatabaseSpecificSQLGenerator sqlGenerator;
    @Mock
    private FineractProperties fineractProperties;
    @Mock
    private FineractProperties.FineractQueryProperties queryProperties;
    @Mock
    private SQLQueryFactory queryFactory;

    private LoanLockingServiceImpl underTest;

    @BeforeEach
    void setUp() {
        lenient().when(fineractProperties.getQuery()).thenReturn(queryProperties);
        lenient().when(queryProperties.getInClauseParameterSizeLimit()).thenReturn(1000);
        when(queryFactory.insert(mLoanAccountLocks))
                .thenReturn(new SQLQueryFactory(PostgreSQLTemplates.DEFAULT, () -> null).insert(mLoanAccountLocks));
        underTest = new LoanLockingServiceImpl(jdbcTemplate, sqlGenerator, fineractProperties, queryFactory);
        clearInvocations(queryFactory);
    }

    @Test
    void upgradeLockSkipsQueryWhenAccountsListIsEmpty() {
        underTest.upgradeLock(List.of(), LockOwner.LOAN_COB_CHUNK_PROCESSING);

        verifyNoInteractions(jdbcTemplate, queryFactory);
    }

    @ParameterizedTest
    @MethodSource("sqlTemplates")
    void upgradeLockUpdatesVersionOwnerAndPlacedOnForEachLoanId(final SQLTemplates templates, final String expectedSql) {
        final List<Long> loanIds = List.of(10L, 20L, 30L);
        when(queryProperties.getInClauseParameterSizeLimit()).thenReturn(2);
        final List<List<SQLBindings>> executedBatches = new ArrayList<>();
        when(queryFactory.update(mLoanAccountLocks))
                .thenAnswer(invocation -> new SQLUpdateClause((Connection) null, new Configuration(templates), mLoanAccountLocks) {

                    @Override
                    public long execute() {
                        executedBatches.add(getSQL());
                        return getBatchCount();
                    }
                });

        underTest.upgradeLock(loanIds, LockOwner.LOAN_COB_CHUNK_PROCESSING);

        assertThat(executedBatches).hasSize(2);
        assertThat(executedBatches.get(0)).hasSize(2);
        assertThat(executedBatches.get(1)).hasSize(1);

        final List<SQLBindings> allBindings = executedBatches.stream().flatMap(List::stream).toList();
        for (int i = 0; i < loanIds.size(); i++) {
            final SQLBindings bindings = allBindings.get(i);
            assertThat(normalize(bindings.getSQL())).isEqualTo(expectedSql);
            final List<Object> params = bindings.getNullFriendlyBindings();
            assertThat(params).hasSize(4);
            assertThat(params.get(0)).isEqualTo(1L);
            assertThat(params.get(1)).isEqualTo(LockOwner.LOAN_COB_CHUNK_PROCESSING.name());
            assertThat(params.get(2)).isInstanceOf(OffsetDateTime.class);
            assertThat(params.get(3)).isEqualTo(loanIds.get(i));
        }
        verifyNoInteractions(jdbcTemplate);
    }

    private static Stream<Arguments> sqlTemplates() {
        return Stream.of(Arguments.of(MySQLTemplates.builder().build(),
                "update m_loan_account_locks set version = version + ?, lock_owner = ?, lock_placed_on = ? where m_loan_account_locks.loan_id = ?"),
                Arguments.of(PostgreSQLTemplates.builder().build(),
                        "update m_loan_account_locks set \"version\" = \"version\" + ?, lock_owner = ?, lock_placed_on = ? where m_loan_account_locks.loan_id = ?"));
    }

    private static String normalize(final String sql) {
        return sql.replaceAll("\\s+", " ").trim();
    }
}
