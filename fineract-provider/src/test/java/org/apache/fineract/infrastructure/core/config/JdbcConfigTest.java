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
package org.apache.fineract.infrastructure.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.apache.fineract.command.jdbc.store.domain.JdbcCommandRepository;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSourceServiceFactory;
import org.apache.fineract.infrastructure.documentmanagement.domain.DocumentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.data.jdbc.core.dialect.JdbcMySqlDialect;
import org.springframework.data.jdbc.core.dialect.JdbcPostgresDialect;
import org.springframework.data.jdbc.repository.config.EnableJdbcRepositories;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;

class JdbcConfigTest {

    @Test
    void usesPostgresDialectForPostgreSQL() {
        DatabaseTypeResolver resolver = mock(DatabaseTypeResolver.class);
        when(resolver.isPostgreSQL()).thenReturn(true);

        assertThat(new JdbcConfig().jdbcDialect(resolver)).isInstanceOf(JdbcPostgresDialect.class);
    }

    @Test
    void preservesIdentifierQuotingAndCaseForMySQLAndMariaDB() {
        DatabaseTypeResolver resolver = mock(DatabaseTypeResolver.class);
        when(resolver.isPostgreSQL()).thenReturn(false);

        JdbcDialect dialect = new JdbcConfig().jdbcDialect(resolver);

        assertThat(dialect).isInstanceOf(JdbcMySqlDialect.class);
        assertThat(dialect.getIdentifierProcessing().quote("name")).isEqualTo("`name`");
        assertThat(dialect.getIdentifierProcessing().standardizeLetterCase("TableName")).isEqualTo("tablename");
    }

    @Test
    void repositoriesUseTheJdbcTransactionManager() {
        EnableJdbcRepositories repositories = JdbcConfig.class.getAnnotation(EnableJdbcRepositories.class);
        assertThat(repositories.transactionManagerRef()).isEqualTo("jdbcTransactionManager");
    }

    @Test
    void repositoriesStartWithoutOpeningATenantConnection() {
        RoutingDataSource dataSource = new RoutingDataSource();
        RoutingDataSourceServiceFactory routing = mock(RoutingDataSourceServiceFactory.class);
        new ApplicationContextRunner().withUserConfiguration(JdbcConfig.class)
                .withConfiguration(AutoConfigurations.of(DataJdbcRepositoriesAutoConfiguration.class))
                .withBean(RoutingDataSource.class, () -> dataSource).withBean(RoutingDataSourceServiceFactory.class, () -> routing)
                .withBean(DatabaseTypeResolver.class, () -> mock(DatabaseTypeResolver.class))
                .withBean("jdbcTransactionManager", JdbcTransactionManager.class, () -> new JdbcTransactionManager(dataSource))
                .run(context -> {
                    assertThat(context).hasSingleBean(JdbcCommandRepository.class).hasSingleBean(DocumentRepository.class);
                    assertThat(context.getBean(NamedParameterJdbcTemplate.class).getJdbcTemplate().getDataSource()).isSameAs(dataSource);
                    verifyNoInteractions(routing);
                });
    }
}
