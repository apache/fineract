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

import static org.apache.fineract.query.QMProvisioningCriteria.mProvisioningCriteria;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.glaccount.service.GLAccountReadPlatformService;
import org.apache.fineract.organisation.provisioning.data.ProvisioningCriteriaData;
import org.apache.fineract.portfolio.loanproduct.service.LoanProductReadPlatformService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ProvisioningCriteriaListDatabaseTest.ServiceConfiguration.class)
@Transactional
class ProvisioningCriteriaListDatabaseTest extends QuerydslDatabaseTest {

    private static final long CREATED_BY_MIFOS = 9501L;
    private static final long WITHOUT_CREATOR = 9502L;

    private final ProvisioningCriteriaReadPlatformService service;
    private final SQLQueryFactory queryFactory;

    @Configuration
    static class ServiceConfiguration {

        // A bean, so that the service's own @Transactional runs.
        @Bean
        ProvisioningCriteriaReadPlatformService provisioningCriteriaReadPlatformService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            final LoanProductReadPlatformService loanProducts = mock(LoanProductReadPlatformService.class);
            return new ProvisioningCriteriaReadPlatformServiceImpl(jdbcTemplate, mock(ProvisioningCategoryReadPlatformService.class),
                    loanProducts, mock(GLAccountReadPlatformService.class), loanProducts, queryFactory);
        }
    }

    @BeforeEach
    void insertFixtures() {
        insertCriteria(CREATED_BY_MIFOS, "Standard", 1L);
        insertCriteria(WITHOUT_CREATOR, "Imported", null);
    }

    @Test
    void opensTransactionForStandaloneRead() {
        TestTransaction.flagForRollback();
        TestTransaction.end();

        assertThat(service.retrieveAllProvisioningCriterias()).extracting(ProvisioningCriteriaData::getCriteriaId)
                .doesNotContain(CREATED_BY_MIFOS, WITHOUT_CREATOR);
    }

    @Test
    void retrievesEveryCriteriaWithTheUserWhoCreatedIt() {
        final List<ProvisioningCriteriaData> criteria = fixtures(service.retrieveAllProvisioningCriterias());

        assertThat(criteria).extracting(ProvisioningCriteriaData::getCriteriaId).containsExactlyInAnyOrder(CREATED_BY_MIFOS,
                WITHOUT_CREATOR);
        assertThat(criteria).filteredOn(data -> data.getCriteriaId() == CREATED_BY_MIFOS).singleElement()
                .returns("Standard", ProvisioningCriteriaData::getCriteriaName).returns("mifos", ProvisioningCriteriaData::getCreatedBy);
        assertThat(criteria).filteredOn(data -> data.getCriteriaId() == WITHOUT_CREATOR).singleElement()
                .returns("Imported", ProvisioningCriteriaData::getCriteriaName).returns(null, ProvisioningCriteriaData::getCreatedBy);
    }

    private static List<ProvisioningCriteriaData> fixtures(final List<ProvisioningCriteriaData> criteria) {
        return criteria.stream().filter(data -> List.of(CREATED_BY_MIFOS, WITHOUT_CREATOR).contains(data.getCriteriaId())).toList();
    }

    private void insertCriteria(final long id, final String name, final Long createdBy) {
        queryFactory.insert(mProvisioningCriteria).set(mProvisioningCriteria.id, id).set(mProvisioningCriteria.criteriaName, name)
                .set(mProvisioningCriteria.createdbyId, createdBy).execute();
    }
}
