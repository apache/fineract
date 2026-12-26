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
import static org.apache.fineract.query.QMCreditbureauConfiguration.mCreditbureauConfiguration;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauConfigurationData;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(CreditBureauReadConfigurationServiceImpl.class)
class CreditBureauConfigurationByOrganisationDatabaseTest extends QuerydslDatabaseTest {

    private static final long BUREAU_ID = 914_001L;
    private static final long OTHER_ID = 914_002L;
    private static final long TRANSACTION_BUREAU_ID = 914_003L;
    private static final String LONG_VALUE = "report".repeat(100);

    private final CreditBureauReadConfigurationService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @MockitoBean
    private PlatformSecurityContext context;

    @BeforeAll
    void setUp() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertBureau(BUREAU_ID, "North");
            insertBureau(OTHER_ID, "South");
            insertBureau(TRANSACTION_BUREAU_ID, "West");
            insertConfiguration(914_011L, BUREAU_ID, "format", LONG_VALUE, "Report format");
            insertConfiguration(914_012L, BUREAU_ID, "timeout", null, null);
            insertConfiguration(914_013L, BUREAU_ID, null, "optional", null);
            insertConfiguration(914_014L, OTHER_ID, "format", "xml", "Other");
            insertConfiguration(914_015L, null, "format", "text", "Unassigned");
        });
    }

    private void insertBureau(final long id, final String name) {
        queryFactory.insert(mCreditbureau).set(mCreditbureau.id, id).set(mCreditbureau.name, name).set(mCreditbureau.product, "Score")
                .set(mCreditbureau.country, "Kenya").set(mCreditbureau.implementationKey, name).execute();
    }

    private void insertConfiguration(final long id, final Long bureauId, final String key, final String value, final String description) {
        queryFactory.insert(mCreditbureauConfiguration).set(mCreditbureauConfiguration.id, id)
                .set(mCreditbureauConfiguration.organisationCreditbureauId, bureauId).set(mCreditbureauConfiguration.configkey, key)
                .set(mCreditbureauConfiguration.value, value).set(mCreditbureauConfiguration.description, description).execute();
    }

    @AfterAll
    void tearDown() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mCreditbureauConfiguration).where(mCreditbureauConfiguration.id.between(914_011L, 914_016L)).execute();
            queryFactory.delete(mCreditbureau).where(mCreditbureau.id.in(BUREAU_ID, OTHER_ID, TRANSACTION_BUREAU_ID)).execute();
        });
    }

    @Test
    void returnsOnlyMatchingRowsAndPreservesNullFields() {
        assertThat(service.readConfigurationByOrganisationCreditBureauId(BUREAU_ID)).containsExactlyInAnyOrder(
                CreditBureauConfigurationData.instance(914_011L, "format", LONG_VALUE, BUREAU_ID, "Report format"),
                CreditBureauConfigurationData.instance(914_012L, "timeout", null, BUREAU_ID, null),
                CreditBureauConfigurationData.instance(914_013L, null, "optional", BUREAU_ID, null));
        assertThat(service.readConfigurationByOrganisationCreditBureauId(OTHER_ID))
                .containsExactly(CreditBureauConfigurationData.instance(914_014L, "format", "xml", OTHER_ID, "Other"));
    }

    @ParameterizedTest
    @ValueSource(longs = { 914_011L, 0L, -1L })
    void returnsAnEmptyCollectionForAnAbsentBureau(final long id) {
        assertThat(service.readConfigurationByOrganisationCreditBureauId(id)).isEmpty();
    }

    @Test
    void propagatesAuthenticationFailure() {
        when(context.authenticatedUser()).thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class, () -> service.readConfigurationByOrganisationCreditBureauId(BUREAU_ID));
    }

    @Test
    void seesTheCallersUncommittedConfigurationAndRespectsRollbackAndCommit() {
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        final CreditBureauConfigurationData expected = CreditBureauConfigurationData.instance(914_016L, "type", "basic",
                TRANSACTION_BUREAU_ID, null);
        transaction.executeWithoutResult(status -> {
            insertConfiguration(914_016L, TRANSACTION_BUREAU_ID, "type", "basic", null);
            assertThat(service.readConfigurationByOrganisationCreditBureauId(TRANSACTION_BUREAU_ID)).containsExactly(expected);
            status.setRollbackOnly();
        });
        assertThat(service.readConfigurationByOrganisationCreditBureauId(TRANSACTION_BUREAU_ID)).isEmpty();
        transaction.executeWithoutResult(status -> insertConfiguration(914_016L, TRANSACTION_BUREAU_ID, "type", "basic", null));
        assertThat(service.readConfigurationByOrganisationCreditBureauId(TRANSACTION_BUREAU_ID)).containsExactly(expected);
    }
}
