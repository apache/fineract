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
package org.apache.fineract.organisation.provisioning.service;

import static org.apache.fineract.query.QAccGlAccount.accGlAccount;
import static org.apache.fineract.query.QMProvisionCategory.mProvisionCategory;
import static org.apache.fineract.query.QMProvisioningCriteria.mProvisioningCriteria;
import static org.apache.fineract.query.QMProvisioningCriteriaDefinition.mProvisioningCriteriaDefinition;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCriteriaData;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCriteriaDefinitionData;
import org.apache.fineract.organisation.provisioning.exception.ProvisioningCriteriaNotFoundException;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ProvisioningCriteriaReadPlatformServiceImpl.class)
@MockitoBean(types = { ProvisioningCategoryReadPlatformService.class, LoanProductReadPlatformService.class,
        GLAccountReadPlatformService.class })
@Transactional
class ProvisioningCriteriaByIdDatabaseTest extends QuerydslDatabaseTest {

    private static final long CRITERIA = 9501L;
    private static final long OTHER_CRITERIA = 9502L;
    private static final long CATEGORY = 9401L;
    private static final long OTHER_CATEGORY = 9402L;
    private static final long LIABILITY = 9601L;
    private static final long EXPENSE = 9602L;

    private final ProvisioningCriteriaReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final LoanProductReadPlatformService loanProducts;

    @BeforeEach
    void insertFixtures() {
        insertCategory(CATEGORY, "Test standard");
        insertCategory(OTHER_CATEGORY, "Test doubtful");
        insertCriteria(CRITERIA, "Test criteria");
        insertCriteria(OTHER_CRITERIA, "Other criteria");
        insertAccount(LIABILITY, "Provision liability", "PRV-L", 2);
        insertAccount(EXPENSE, "Provision expense", "PRV-E", 5);

        insertDefinition(9701L, CRITERIA, CATEGORY, 0L, 30L, "1.50", LIABILITY, EXPENSE);
        insertDefinition(9702L, CRITERIA, OTHER_CATEGORY, 31L, 90L, "25.00", null, null);
        insertDefinition(9703L, OTHER_CRITERIA, CATEGORY, 0L, 30L, "2.00", LIABILITY, EXPENSE);
    }

    @Test
    void opensTransactionForStandaloneRead() {
        // Commit the fixtures, so that the read outside the test transaction finds the criteria and runs the QueryDSL
        // query.
        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            final ProvisioningCriteriaData criteria = service.retrieveProvisioningCriteria(OTHER_CRITERIA);
            assertThat(criteria.getCriteriaName()).isEqualTo("Other criteria");
            assertThat(criteria.getDefinitions()).extracting(ProvisioningCriteriaDefinitionData::getId).containsExactly(9703L);
        } finally {
            TestTransaction.start();
            queryFactory.delete(mProvisioningCriteriaDefinition).where(mProvisioningCriteriaDefinition.id.in(9701L, 9702L, 9703L))
                    .execute();
            queryFactory.delete(mProvisioningCriteria).where(mProvisioningCriteria.id.in(CRITERIA, OTHER_CRITERIA)).execute();
            queryFactory.delete(accGlAccount).where(accGlAccount.id.in(LIABILITY, EXPENSE)).execute();
            queryFactory.delete(mProvisionCategory).where(mProvisionCategory.id.in(CATEGORY, OTHER_CATEGORY)).execute();
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void retrievesTheCriteriaWithOnlyItsOwnDefinitions() {
        final ProvisioningCriteriaData criteria = service.retrieveProvisioningCriteria(CRITERIA);

        assertThat(criteria.getCriteriaId()).isEqualTo(CRITERIA);
        assertThat(criteria.getCriteriaName()).isEqualTo("Test criteria");
        assertThat(criteria.getDefinitions()).extracting(ProvisioningCriteriaDefinitionData::getId).containsExactlyInAnyOrder(9701L, 9702L);
    }

    @Test
    void mapsJoinedNamesAndKeepsZeroForMissingAccounts() {
        final ProvisioningCriteriaDefinitionData withAccounts = new ProvisioningCriteriaDefinitionData().setId(9701L)
                .setCategoryId(CATEGORY).setCategoryName("Test standard").setMinAge(0L).setMaxAge(30L)
                .setProvisioningPercentage(new BigDecimal("1.50")).setLiabilityAccount(LIABILITY).setLiabilityCode("PRV-L")
                .setLiabilityName("Provision liability").setExpenseAccount(EXPENSE).setExpenseCode("PRV-E")
                .setExpenseName("Provision expense");
        // The old row mapper read a missing account with ResultSet.getLong, which gives 0.
        final ProvisioningCriteriaDefinitionData withoutAccounts = new ProvisioningCriteriaDefinitionData().setId(9702L)
                .setCategoryId(OTHER_CATEGORY).setCategoryName("Test doubtful").setMinAge(31L).setMaxAge(90L)
                .setProvisioningPercentage(new BigDecimal("25.00")).setLiabilityAccount(0L).setExpenseAccount(0L);

        assertThat(service.retrieveProvisioningCriteria(CRITERIA).getDefinitions()).containsExactlyInAnyOrder(withAccounts,
                withoutAccounts);
    }

    @Test
    void rejectsMissingCriteriaBeforeLookingUpLoanProducts() {
        final Long criteriaId = 9599L;
        final ProvisioningCriteriaNotFoundException exception = assertThrows(ProvisioningCriteriaNotFoundException.class,
                () -> service.retrieveProvisioningCriteria(criteriaId));

        assertThat(exception.getGlobalisationMessageCode()).isEqualTo("error.msg.provisioning.criteria.id.invalid");
        assertThat(exception.getDefaultUserMessageArgs()).containsExactly(criteriaId);
        assertThat(exception).hasCauseInstanceOf(EmptyResultDataAccessException.class);
        verifyNoInteractions(loanProducts);
    }

    private void insertCategory(final long id, final String name) {
        queryFactory.insert(mProvisionCategory).set(mProvisionCategory.id, id).set(mProvisionCategory.categoryName, name).execute();
    }

    private void insertCriteria(final long id, final String name) {
        queryFactory.insert(mProvisioningCriteria).set(mProvisioningCriteria.id, id).set(mProvisioningCriteria.criteriaName, name)
                .execute();
    }

    private void insertAccount(final long id, final String name, final String code, final int classification) {
        queryFactory.insert(accGlAccount).set(accGlAccount.id, id).set(accGlAccount.name, name).set(accGlAccount.glCode, code)
                .set(accGlAccount.accountUsage, 1).set(accGlAccount.classificationEnum, classification).set(accGlAccount.disabled, false)
                .set(accGlAccount.manualJournalEntriesAllowed, true).execute();
    }

    private void insertDefinition(final long id, final long criteria, final long category, final long minAge, final long maxAge,
            final String percentage, final Long liability, final Long expense) {
        queryFactory.insert(mProvisioningCriteriaDefinition).set(mProvisioningCriteriaDefinition.id, id)
                .set(mProvisioningCriteriaDefinition.criteriaId, criteria).set(mProvisioningCriteriaDefinition.categoryId, category)
                .set(mProvisioningCriteriaDefinition.minAge, minAge).set(mProvisioningCriteriaDefinition.maxAge, maxAge)
                .set(mProvisioningCriteriaDefinition.provisionPercentage, new BigDecimal(percentage))
                .set(mProvisioningCriteriaDefinition.liabilityAccount, liability)
                .set(mProvisioningCriteriaDefinition.expenseAccount, expense).execute();
    }
}
