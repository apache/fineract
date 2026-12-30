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
package org.apache.fineract.portfolio.client.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.portfolio.client.domain.ClientNonPersonRepositoryWrapper;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.mapper.ClientMapper;
import org.apache.fineract.portfolio.collateralmanagement.service.ClientCollateralReadService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ClientTransferProposalDateDatabaseTest.TestConfig.class)
class ClientTransferProposalDateDatabaseTest extends QuerydslDatabaseTest {

    private static final long CLIENT_WITH_DATE = 990_961L;
    private static final long CLIENT_WITHOUT_DATE = 990_962L;
    private static final long UNKNOWN_CLIENT = 990_963L;
    private static final LocalDate PROPOSAL_DATE = LocalDate.of(2024, 2, 29);

    private final JdbcTemplate jdbcTemplate;
    private final ClientReadPlatformService service;

    @Configuration
    static class TestConfig {

        @Bean
        ClientReadPlatformService clientReadPlatformService(final JdbcTemplate jdbcTemplate, final SQLQueryFactory queryFactory) {
            return new ClientReadPlatformServiceImpl(jdbcTemplate, mock(PlatformSecurityContext.class),
                    mock(CodeValueReadPlatformService.class), queryFactory, mock(PaginationHelper.class),
                    mock(DatabaseSpecificSQLGenerator.class), mock(ColumnValidator.class), mock(ClientCollateralReadService.class),
                    mock(ClientRepositoryWrapper.class), mock(ClientNonPersonRepositoryWrapper.class), mock(ClientMapper.class),
                    mock(InputValidator.class));
        }
    }

    @BeforeEach
    void setUp() {
        insertClient(CLIENT_WITH_DATE, Date.valueOf(PROPOSAL_DATE));
        insertClient(CLIENT_WITHOUT_DATE, null);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_client where id in (?, ?)", CLIENT_WITH_DATE, CLIENT_WITHOUT_DATE);
    }

    @Test
    void returnsStoredTransferProposalDate() {
        assertEquals(PROPOSAL_DATE, service.retrieveClientTransferProposalDate(CLIENT_WITH_DATE));
    }

    @Test
    void returnsNullWhenClientHasNoTransferProposalDate() {
        assertNull(service.retrieveClientTransferProposalDate(CLIENT_WITHOUT_DATE));
    }

    @Test
    void returnsNullWhenClientDoesNotExist() {
        assertNull(service.retrieveClientTransferProposalDate(UNKNOWN_CLIENT));
    }

    @Test
    void returnsNullWhenClientIdIsNull() {
        assertNull(service.retrieveClientTransferProposalDate(null));
    }

    private void insertClient(final long id, final Date transferDate) {
        jdbcTemplate.update(
                "insert into m_client (id, account_no, office_id, display_name, status_enum, is_staff, proposed_transfer_date, "
                        + "created_by, created_on_utc, last_modified_by, last_modified_on_utc) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                id, "transfer" + id, 1L, "Transfer test client", 300, false, transferDate, 1L, 1L);
    }
}
