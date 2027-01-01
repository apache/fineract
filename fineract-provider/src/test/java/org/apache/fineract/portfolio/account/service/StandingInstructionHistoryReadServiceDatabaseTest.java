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
package org.apache.fineract.portfolio.account.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.Page;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.security.utils.ColumnValidator;
import org.apache.fineract.portfolio.account.data.StandingInstructionDTO;
import org.apache.fineract.portfolio.account.data.StandingInstructionHistoryData;
import org.apache.fineract.portfolio.account.domain.AccountTransferRecurrenceType;
import org.apache.fineract.portfolio.account.domain.AccountTransferType;
import org.apache.fineract.portfolio.account.domain.StandingInstructionHistoryStatus;
import org.apache.fineract.portfolio.account.domain.StandingInstructionPriority;
import org.apache.fineract.portfolio.account.domain.StandingInstructionStatus;
import org.apache.fineract.portfolio.account.domain.StandingInstructionType;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the date filters of {@link StandingInstructionHistoryReadService} against a real database. PostgreSQL does not
 * compare the {@code execution_time} timestamp with text, so the dates must reach the query as dates.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(StandingInstructionHistoryReadServiceDatabaseTest.TestConfig.class)
@Transactional
class StandingInstructionHistoryReadServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long HEAD_OFFICE_ID = 1L;
    private static final long APP_USER_ID = 1L;
    private static final long CLIENT_ID = 990_701L;
    private static final long TRANSFER_DETAILS_ID = 990_711L;
    private static final long INSTRUCTION_ID = 990_721L;
    private static final long FIRST_RUN_ID = 990_731L;
    private static final long SECOND_RUN_ID = 990_732L;
    private static final long THIRD_RUN_ID = 990_733L;
    private static final LocalDate FIRST_RUN_DATE = LocalDate.of(2026, 3, 1);
    private static final LocalDate SECOND_RUN_DATE = LocalDate.of(2026, 3, 10);
    private static final LocalDate THIRD_RUN_DATE = LocalDate.of(2026, 3, 20);

    private final JdbcTemplate jdbcTemplate;
    private final StandingInstructionHistoryReadService standingInstructionHistoryReadService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        StandingInstructionHistoryReadService standingInstructionHistoryReadService(final JdbcTemplate jdbcTemplate) {
            final boolean isPostgreSQL = Boolean.TRUE.equals(jdbcTemplate.execute(
                    (ConnectionCallback<Boolean>) connection -> "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())));
            final DatabaseTypeResolver databaseTypeResolver = mock(DatabaseTypeResolver.class);
            when(databaseTypeResolver.isPostgreSQL()).thenReturn(isPostgreSQL);
            when(databaseTypeResolver.isMySQL()).thenReturn(!isPostgreSQL);
            final DatabaseSpecificSQLGenerator sqlGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver,
                    mock(RoutingDataSource.class));
            return new StandingInstructionHistoryReadServiceImpl(jdbcTemplate, mock(ColumnValidator.class), sqlGenerator,
                    new PaginationHelper(sqlGenerator, databaseTypeResolver));
        }
    }

    @BeforeEach
    void setUp() {
        insertClient();
        insertStandingInstruction();
        insertRun(FIRST_RUN_ID, FIRST_RUN_DATE.atTime(23, 59, 59));
        insertRun(SECOND_RUN_ID, SECOND_RUN_DATE.atStartOfDay());
        insertRun(THIRD_RUN_ID, THIRD_RUN_DATE.atStartOfDay());
    }

    @Test
    void listsTheRunsFromADateOn() {
        assertEquals(List.of(SECOND_RUN_DATE, THIRD_RUN_DATE), runDates(retrieveHistory(SECOND_RUN_DATE, null)));
    }

    @Test
    void listsTheRunsBeforeADate() {
        assertEquals(List.of(FIRST_RUN_DATE, SECOND_RUN_DATE), runDates(retrieveHistory(null, THIRD_RUN_DATE)));
    }

    @Test
    void listsTheRunsBetweenTwoDates() {
        assertEquals(List.of(SECOND_RUN_DATE), runDates(retrieveHistory(SECOND_RUN_DATE, THIRD_RUN_DATE)));
    }

    @Test
    void countsTheRunsBeyondThePageWithTheSameDates() {
        final SearchParameters firstRowOnly = SearchParameters.builder().limit(1).build();

        final Page<StandingInstructionHistoryData> page = retrieveHistory(firstRowOnly, SECOND_RUN_DATE, null);

        assertEquals(1, page.getPageItems().size());
        assertEquals(2, page.getTotalFilteredRecords());
    }

    private Page<StandingInstructionHistoryData> retrieveHistory(final LocalDate from, final LocalDate to) {
        return retrieveHistory(SearchParameters.builder().limit(10).build(), from, to);
    }

    private Page<StandingInstructionHistoryData> retrieveHistory(final SearchParameters paging, final LocalDate from, final LocalDate to) {
        final StandingInstructionDTO filters = new StandingInstructionDTO(paging, null, null, CLIENT_ID, null, null, from, to);
        return standingInstructionHistoryReadService.retrieveAll(filters);
    }

    private static List<LocalDate> runDates(final Page<StandingInstructionHistoryData> page) {
        return page.getPageItems().stream().map(StandingInstructionHistoryData::getExecutionTime).sorted().toList();
    }

    private void insertClient() {
        jdbcTemplate.update(
                "insert into m_client (id, account_no, office_id, display_name, created_by, created_on_utc, last_modified_by, "
                        + "last_modified_on_utc) values (?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                CLIENT_ID, "SIH" + CLIENT_ID, HEAD_OFFICE_ID, "Run history test client", APP_USER_ID, APP_USER_ID);
    }

    private void insertStandingInstruction() {
        jdbcTemplate.update(
                "insert into m_account_transfer_details (id, from_office_id, to_office_id, from_client_id, to_client_id, "
                        + "transfer_type) values (?, ?, ?, ?, ?, ?)",
                TRANSFER_DETAILS_ID, HEAD_OFFICE_ID, HEAD_OFFICE_ID, CLIENT_ID, CLIENT_ID, AccountTransferType.ACCOUNT_TRANSFER.getValue());
        jdbcTemplate.update(
                "insert into m_account_transfer_standing_instructions (id, name, account_transfer_details_id, priority, status, "
                        + "instruction_type, valid_from, recurrence_type) values (?, ?, ?, ?, ?, ?, ?, ?)",
                INSTRUCTION_ID, "Run history test instruction", TRANSFER_DETAILS_ID, StandingInstructionPriority.URGENT.getValue(),
                StandingInstructionStatus.ACTIVE.getValue(), StandingInstructionType.FIXED.getValue(), FIRST_RUN_DATE,
                AccountTransferRecurrenceType.PERIODIC.getValue());
    }

    private void insertRun(final long id, final LocalDateTime executionTime) {
        jdbcTemplate.update(
                "insert into m_account_transfer_standing_instructions_history (id, standing_instruction_id, status, execution_time, "
                        + "amount) values (?, ?, ?, ?, ?)",
                id, INSTRUCTION_ID, StandingInstructionHistoryStatus.SUCCESS.getValue(), executionTime, BigDecimal.TEN);
    }
}
