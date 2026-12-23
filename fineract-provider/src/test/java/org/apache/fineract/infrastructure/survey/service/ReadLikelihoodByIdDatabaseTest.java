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
package org.apache.fineract.infrastructure.survey.service;

import static org.apache.fineract.query.QPpiLikelihoods.ppiLikelihoods;
import static org.apache.fineract.query.QPpiLikelihoodsPpi.ppiLikelihoodsPpi;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.survey.data.LikelihoodData;
import org.apache.fineract.infrastructure.survey.data.LikelihoodStatus;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(ReadLikelihoodServiceImpl.class)
class ReadLikelihoodByIdDatabaseTest extends QuerydslDatabaseTest {

    private static final long LIKELIHOOD_ID = 901_001L;
    private static final long OTHER_LIKELIHOOD_ID = 901_002L;
    private static final long MISSING_LIKELIHOOD_ID = 901_999L;
    private static final long ENABLED_PPI_ID = 902_001L;
    private static final long DISABLED_PPI_ID = 902_002L;
    private static final long UNMATCHED_JOIN_PPI_ID = 902_003L;

    private final ReadLikelihoodService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @BeforeAll
    void setUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertLikelihood(LIKELIHOOD_ID, "PPI_100", "100% National Poverty Line");
            insertLikelihood(OTHER_LIKELIHOOD_ID, "PPI_200", "200% National Poverty Line");
            insertLikelihoodPpi(ENABLED_PPI_ID, LIKELIHOOD_ID, "kenya_2026", Math.toIntExact(LikelihoodStatus.ENABLED));
            insertLikelihoodPpi(DISABLED_PPI_ID, OTHER_LIKELIHOOD_ID, "ghana_2026", Math.toIntExact(LikelihoodStatus.DISABLED));
            insertLikelihoodPpi(UNMATCHED_JOIN_PPI_ID, MISSING_LIKELIHOOD_ID, "orphan_2026", Math.toIntExact(LikelihoodStatus.ENABLED));
        });
    }

    private void insertLikelihood(final long id, final String code, final String name) {
        queryFactory.insert(ppiLikelihoods).set(ppiLikelihoods.id, id).set(ppiLikelihoods.code, code).set(ppiLikelihoods.name, name)
                .execute();
    }

    private void insertLikelihoodPpi(final long id, final long likelihoodId, final String ppiName, final int enabled) {
        queryFactory.insert(ppiLikelihoodsPpi).set(ppiLikelihoodsPpi.id, id).set(ppiLikelihoodsPpi.likelihoodId, likelihoodId)
                .set(ppiLikelihoodsPpi.ppiName, ppiName).set(ppiLikelihoodsPpi.enabled, enabled).execute();
    }

    @AfterAll
    void tearDown() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(ppiLikelihoodsPpi).where(ppiLikelihoodsPpi.id.in(ENABLED_PPI_ID, DISABLED_PPI_ID, UNMATCHED_JOIN_PPI_ID))
                    .execute();
            queryFactory.delete(ppiLikelihoods).where(ppiLikelihoods.id.in(LIKELIHOOD_ID, OTHER_LIKELIHOOD_ID)).execute();
        });
    }

    @Test
    void retrievesOnlyTheRequestedLikelihoodPpiRowRegardlessOfEnabledStatus() {
        assertEquals(
                new LikelihoodData().setResourceId(ENABLED_PPI_ID).setLikeliHoodCode("PPI_100")
                        .setLikeliHoodName("100% National Poverty Line").setEnabled(LikelihoodStatus.ENABLED),
                service.retrieve(ENABLED_PPI_ID));
        assertEquals(
                new LikelihoodData().setResourceId(DISABLED_PPI_ID).setLikeliHoodCode("PPI_200")
                        .setLikeliHoodName("200% National Poverty Line").setEnabled(LikelihoodStatus.DISABLED),
                service.retrieve(DISABLED_PPI_ID));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = { LIKELIHOOD_ID, UNMATCHED_JOIN_PPI_ID, 0L, -1L })
    void requiresOneResultForAnAbsentOrUnmatchedLikelihoodPpiId(final Long id) {
        final EmptyResultDataAccessException exception = assertThrows(EmptyResultDataAccessException.class, () -> service.retrieve(id));
        assertEquals(1, exception.getExpectedSize());
        assertEquals(0, exception.getActualSize());
    }

    @Test
    void seesTheCallersUncommittedChangesAndTheirRollback() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.update(ppiLikelihoods).set(ppiLikelihoods.name, "Updated Line").where(ppiLikelihoods.id.eq(LIKELIHOOD_ID))
                    .execute();
            queryFactory.update(ppiLikelihoodsPpi).set(ppiLikelihoodsPpi.enabled, Math.toIntExact(LikelihoodStatus.DISABLED))
                    .where(ppiLikelihoodsPpi.id.eq(ENABLED_PPI_ID)).execute();

            final LikelihoodData uncommitted = service.retrieve(ENABLED_PPI_ID);
            assertEquals("Updated Line", uncommitted.getLikeliHoodName());
            assertEquals(LikelihoodStatus.DISABLED, uncommitted.getEnabled());

            status.setRollbackOnly();
        });

        final LikelihoodData afterRollback = service.retrieve(ENABLED_PPI_ID);
        assertEquals("100% National Poverty Line", afterRollback.getLikeliHoodName());
        assertEquals(LikelihoodStatus.ENABLED, afterRollback.getEnabled());
    }
}
