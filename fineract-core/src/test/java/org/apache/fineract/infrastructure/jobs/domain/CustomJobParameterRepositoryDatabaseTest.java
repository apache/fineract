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
package org.apache.fineract.infrastructure.jobs.domain;

import static org.apache.fineract.query.QBatchCustomJobParameters.batchCustomJobParameters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.querydsl.sql.SQLQueryFactory;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.jobs.data.JobParameterDTO;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Import({ CustomJobParameterRepositoryImpl.class, CustomJobParameterRepositoryDatabaseTest.GeneratorConfiguration.class })
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Isolated
class CustomJobParameterRepositoryDatabaseTest extends QuerydslDatabaseTest {

    private static final String ACCOUNT_IDS_JSON = """
            [{"parameterName":"LoanIds","parameterValue":"[17,42]"}]
            """;
    private static final String BUSINESS_DATE_JSON = """
            [{"parameterName":"BusinessDate","parameterValue":"2026-06-15"}]
            """;

    private final CustomJobParameterRepository repository;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;
    private Set<Long> initialIds;

    @BeforeEach
    void recordExistingIds() {
        initialIds = new TransactionTemplate(transactionManager).execute(status -> readIds());
    }

    @AfterEach
    void deleteFixtures() {
        if (initialIds != null) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                final Set<Long> insertedIds = readIds();
                insertedIds.removeAll(initialIds);
                if (!insertedIds.isEmpty()) {
                    queryFactory.delete(batchCustomJobParameters).where(batchCustomJobParameters.id.in(insertedIds)).execute();
                }
            });
        }
    }

    @Test
    void returnsDistinctGeneratedKeysForEveryCommittedParameterSet() {
        final long initialCount = countRows();
        final Long accountIdsKey = saveFixture(Set.of(new JobParameterDTO("LoanIds", "[17,42]")));
        final Long businessDateKey = saveFixture(Set.of(new JobParameterDTO("BusinessDate", "2026-06-15")));
        final Set<JobParameterDTO> parameters = Set.of(new JobParameterDTO("description", "Quote: \"value\", path: C:\\jobs, café"),
                new JobParameterDTO("status", "ready"));
        final Long firstKey = saveFixture(parameters);
        final Long secondKey = saveFixture(parameters);
        final String expectedJson = """
                [
                  {"parameterName":"description","parameterValue":"Quote: \\"value\\", path: C:\\\\jobs, café"},
                  {"parameterName":"status","parameterValue":"ready"}
                ]
                """;

        assertThat(List.of(accountIdsKey, businessDateKey, firstKey, secondKey)).doesNotHaveDuplicates();
        assertThat(countRows()).isEqualTo(initialCount + 4);
        assertStoredJson(accountIdsKey, ACCOUNT_IDS_JSON);
        assertStoredJson(businessDateKey, BUSINESS_DATE_JSON);
        assertStoredJson(firstKey, expectedJson);
        assertStoredJson(secondKey, expectedJson);
    }

    @Test
    void storesAnEmptyArrayAndRejectsANullSetWithoutInserting() {
        final long initialCount = countRows();

        final Long id = saveFixture(Set.of());
        assertStoredJson(id, "[]");
        assertThat(countRows()).isEqualTo(initialCount + 1);

        assertThrows(NullPointerException.class, () -> repository.save(null));
        assertThat(countRows()).isEqualTo(initialCount + 1);
    }

    @Test
    void commitsTheParameterSetWithTheCallerTransaction() {
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        final Long id = transaction.execute(status -> {
            final Long key = saveFixture(Set.of(new JobParameterDTO("BusinessDate", "2026-06-15")));
            assertStoredJson(key, BUSINESS_DATE_JSON);
            return key;
        });

        transaction.executeWithoutResult(status -> assertStoredJson(id, BUSINESS_DATE_JSON));
    }

    @Test
    void rollsBackTheNewParameterSetAndPreservesTheCommittedRow() {
        final Long committedId = saveFixture(Set.of(new JobParameterDTO("LoanIds", "[17,42]")));
        final long committedCount = countRows();
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        final Long rolledBackId = transaction.execute(status -> {
            final Long key = saveFixture(Set.of(new JobParameterDTO("BusinessDate", "2026-06-15")));
            assertStoredJson(key, BUSINESS_DATE_JSON);
            status.setRollbackOnly();
            return key;
        });

        assertThat(repository.findById(rolledBackId)).isEmpty();
        assertThat(countRows()).isEqualTo(committedCount);
        assertStoredJson(committedId, ACCOUNT_IDS_JSON);
    }

    private Set<Long> readIds() {
        return new HashSet<>(queryFactory.select(batchCustomJobParameters.id).from(batchCustomJobParameters).fetch());
    }

    private long countRows() {
        return Objects.requireNonNull(new TransactionTemplate(transactionManager)
                .execute(status -> queryFactory.select(batchCustomJobParameters.id.count()).from(batchCustomJobParameters).fetchOne()));
    }

    private Long saveFixture(final Set<JobParameterDTO> parameters) {
        final Long id = repository.save(parameters);
        assertThat(id).isNotNull();
        return id;
    }

    private void assertStoredJson(final Long id, final String expectedJson) {
        final CustomJobParameter stored = repository.findById(id).orElseThrow();
        final JsonArray actual = JsonParser.parseString(stored.getParameterJson()).getAsJsonArray();
        final JsonArray expected = JsonParser.parseString(expectedJson).getAsJsonArray();
        assertThat(actual).as("stored parameters for generated key %s", id).containsExactlyInAnyOrderElementsOf(expected);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import(DatabaseTypeResolver.class)
    static class GeneratorConfiguration {

        @Bean
        DatabaseSpecificSQLGenerator sqlGenerator(final DatabaseTypeResolver databaseTypeResolver) {
            return new DatabaseSpecificSQLGenerator(databaseTypeResolver, mock(RoutingDataSource.class));
        }
    }
}
