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
package org.apache.fineract.infrastructure.creditbureau.service;

import static org.apache.fineract.query.QMCreditbureau.mCreditbureau;
import static org.apache.fineract.query.QMOrganisationCreditbureau.mOrganisationCreditbureau;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.OrganisationCreditBureauData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(OrganisationCreditBureauReadPlatformServiceImpl.class)
class OrganisationCreditBureauByIdDatabaseTest extends QuerydslDatabaseTest {

    private static final long BUREAU_ID = 901_001L;
    private static final long OTHER_BUREAU_ID = 901_002L;
    private static final long ACTIVE_ID = 902_001L;
    private static final long INACTIVE_ID = 902_002L;

    private final OrganisationCreditBureauReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @MockitoBean
    private PlatformSecurityContext context;

    @BeforeAll
    void setUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertBureau(BUREAU_ID, "North", "Score", "Kenya");
            insertBureau(OTHER_BUREAU_ID, "South", "Report", "Ghana");
            insertMapping(ACTIVE_ID, "Current", BUREAU_ID, true);
            insertMapping(INACTIVE_ID, "Previous", OTHER_BUREAU_ID, false);
        });
    }

    private void insertBureau(final long id, final String name, final String product, final String country) {
        queryFactory.insert(mCreditbureau).set(mCreditbureau.id, id).set(mCreditbureau.name, name).set(mCreditbureau.product, product)
                .set(mCreditbureau.country, country).set(mCreditbureau.implementationKey, name).execute();
    }

    private void insertMapping(final long id, final String alias, final long bureauId, final boolean active) {
        queryFactory.insert(mOrganisationCreditbureau).set(mOrganisationCreditbureau.id, id).set(mOrganisationCreditbureau.alias, alias)
                .set(mOrganisationCreditbureau.creditbureauId, bureauId).set(mOrganisationCreditbureau.isActive, active).execute();
    }

    @AfterAll
    void tearDown() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mOrganisationCreditbureau).where(mOrganisationCreditbureau.id.in(ACTIVE_ID, INACTIVE_ID)).execute();
            queryFactory.delete(mCreditbureau).where(mCreditbureau.id.in(BUREAU_ID, OTHER_BUREAU_ID)).execute();
        });
    }

    @Test
    void retrievesOnlyTheRequestedMappingRegardlessOfActiveStatus() {
        assertEquals(OrganisationCreditBureauData.instance(ACTIVE_ID, "Current", BUREAU_ID, "North", "Score", "Kenya",
                "Score - North - Kenya", true), service.retrieveOrgCreditBureauById(ACTIVE_ID));
        assertEquals(OrganisationCreditBureauData.instance(INACTIVE_ID, "Previous", OTHER_BUREAU_ID, "South", "Report", "Ghana",
                "Report - South - Ghana", false), service.retrieveOrgCreditBureauById(INACTIVE_ID));
    }

    @ParameterizedTest
    @ValueSource(longs = { BUREAU_ID, 0L, -1L })
    void requiresOneResultForAnAbsentOrganisationId(final long id) {
        final EmptyResultDataAccessException exception = assertThrows(EmptyResultDataAccessException.class,
                () -> service.retrieveOrgCreditBureauById(id));
        assertEquals(1, exception.getExpectedSize());
        assertEquals(0, exception.getActualSize());
    }

    @Test
    void authenticatesBeforeLookingUpAnAbsentId() {
        when(context.authenticatedUser()).thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class, () -> service.retrieveOrgCreditBureauById(BUREAU_ID));
    }

    @Test
    void seesTheCallersUncommittedAliasAndItsRollback() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.update(mOrganisationCreditbureau).set(mOrganisationCreditbureau.alias, "Updated")
                    .where(mOrganisationCreditbureau.id.eq(ACTIVE_ID)).execute();
            assertEquals("Updated", service.retrieveOrgCreditBureauById(ACTIVE_ID).getAlias());
            status.setRollbackOnly();
        });
        assertEquals("Current", service.retrieveOrgCreditBureauById(ACTIVE_ID).getAlias());
    }
}
