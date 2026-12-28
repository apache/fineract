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

import static org.apache.fineract.query.QMProvisionCategory.mProvisionCategory;
import static org.apache.fineract.query.QMProvisioningCriteria.mProvisioningCriteria;
import static org.apache.fineract.query.QMProvisioningCriteriaDefinition.mProvisioningCriteriaDefinition;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.organisation.provisioning.domain.ProvisioningCategory;
import org.apache.fineract.organisation.provisioning.domain.ProvisioningCategoryRepository;
import org.apache.fineract.organisation.provisioning.exception.ProvisioningCategoryCannotBeDeletedException;
import org.apache.fineract.organisation.provisioning.exception.ProvisioningCategoryNotFoundException;
import org.apache.fineract.organisation.provisioning.serialization.ProvisioningCategoryDefinitionJsonDeserializer;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the in-use check on the real tenant schema. The delete command runs in the command processing transaction, so
 * each test runs in one too.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Transactional
class ProvisioningCategoryWritePlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long USED_CATEGORY = 9401L;
    private static final long UNUSED_CATEGORY = 9402L;
    private static final long CRITERIA = 9501L;

    private final SQLQueryFactory queryFactory;

    private final ProvisioningCategoryRepository repository = mock(ProvisioningCategoryRepository.class);
    private final ProvisioningCategoryDefinitionJsonDeserializer deserializer = mock(ProvisioningCategoryDefinitionJsonDeserializer.class);
    private final ProvisioningCategory category = mock(ProvisioningCategory.class);

    @BeforeEach
    void insertFixtures() {
        for (final long id : new long[] { USED_CATEGORY, UNUSED_CATEGORY }) {
            queryFactory.insert(mProvisionCategory).set(mProvisionCategory.id, id).set(mProvisionCategory.categoryName, "Category " + id)
                    .execute();
        }
        queryFactory.insert(mProvisioningCriteria).set(mProvisioningCriteria.id, CRITERIA)
                .set(mProvisioningCriteria.criteriaName, "Test provisioning criteria").execute();
        queryFactory.insert(mProvisioningCriteriaDefinition).set(mProvisioningCriteriaDefinition.id, 9601L)
                .set(mProvisioningCriteriaDefinition.criteriaId, CRITERIA).set(mProvisioningCriteriaDefinition.categoryId, USED_CATEGORY)
                .set(mProvisioningCriteriaDefinition.minAge, 0L).set(mProvisioningCriteriaDefinition.maxAge, 30L)
                .set(mProvisioningCriteriaDefinition.provisionPercentage, new BigDecimal("1.00")).execute();
    }

    @Test
    void deletesCategoryThatNoCriteriaDefinitionUses() {
        when(repository.findById(UNUSED_CATEGORY)).thenReturn(Optional.of(category));

        final CommandProcessingResult result = service().deleteProvisioningCateogry(command(UNUSED_CATEGORY));

        assertEquals(UNUSED_CATEGORY, result.getResourceId());
        verify(repository).delete(category);
        // A DELETE has no body, so the create validation must never run on this path.
        verify(deserializer, never()).validateForCreate(anyString());
    }

    @Test
    void refusesToDeleteCategoryThatACriteriaDefinitionUses() {
        when(repository.findById(USED_CATEGORY)).thenReturn(Optional.of(category));

        assertThrows(ProvisioningCategoryCannotBeDeletedException.class, () -> service().deleteProvisioningCateogry(command(USED_CATEGORY)));

        verify(repository, never()).delete(any(ProvisioningCategory.class));
    }

    @Test
    void throwsNotFoundWhenCategoryDoesNotExist() {
        when(repository.findById(UNUSED_CATEGORY)).thenReturn(Optional.empty());

        assertThrows(ProvisioningCategoryNotFoundException.class,
                () -> service().deleteProvisioningCateogry(command(UNUSED_CATEGORY)));

        verify(repository, never()).delete(any(ProvisioningCategory.class));
    }

    private ProvisioningCategoryWritePlatformServiceJpaRepositoryImpl service() {
        return new ProvisioningCategoryWritePlatformServiceJpaRepositoryImpl(repository, deserializer, queryFactory);
    }

    private static JsonCommand command(final long categoryId) {
        final JsonCommand command = mock(JsonCommand.class);
        when(command.entityId()).thenReturn(categoryId);
        return command;
    }
}
