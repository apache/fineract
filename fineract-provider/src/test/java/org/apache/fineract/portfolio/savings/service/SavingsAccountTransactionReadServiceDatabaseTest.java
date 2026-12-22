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
package org.apache.fineract.portfolio.savings.service;

import static org.apache.fineract.portfolio.savings.DepositAccountType.SAVINGS_DEPOSIT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.note.domain.NoteType;
import org.apache.fineract.portfolio.savings.SavingsAccountTransactionType;
import org.apache.fineract.portfolio.savings.data.SavingsAccountTransactionData;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runs the transaction reads of {@link SavingsAccountTransactionReadService} against a real database. A transaction can
 * have several notes, and it must still be read once.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(SavingsAccountTransactionReadServiceDatabaseTest.TestConfig.class)
@Transactional
class SavingsAccountTransactionReadServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long HEAD_OFFICE_ID = 1L;
    private static final long APP_USER_ID = 1L;
    private static final long ACCOUNT_ID = 990_901L;
    private static final long TRANSACTION_ID = 990_911L;
    private static final long FIRST_NOTE_ID = 990_921L;
    private static final long SECOND_NOTE_ID = 990_922L;
    private static final LocalDate DEPOSIT_DATE = LocalDate.of(2026, 3, 1);
    private static final String FIRST_NOTE = "Entered with the deposit";

    private final JdbcTemplate jdbcTemplate;
    private final SavingsAccountTransactionReadService savingsAccountTransactionReadService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        SavingsAccountTransactionReadService savingsAccountTransactionReadService(final JdbcTemplate jdbcTemplate) {
            return new SavingsAccountTransactionReadServiceImpl(jdbcTemplate, mock(SavingsAccountTransactionRepository.class));
        }
    }

    @BeforeEach
    void setUp() {
        insertSavingsAccount();
        insertDeposit();
    }

    @Test
    void readsATransactionWithTwoNotes() {
        insertNote(FIRST_NOTE_ID, FIRST_NOTE);
        insertNote(SECOND_NOTE_ID, "Added later");

        final SavingsAccountTransactionData transaction = retrieveDeposit();

        assertEquals(TRANSACTION_ID, transaction.getId());
        assertEquals(FIRST_NOTE, transaction.getNote());
    }

    @Test
    void listsATransactionWithTwoNotesOnce() {
        insertNote(FIRST_NOTE_ID, FIRST_NOTE);
        insertNote(SECOND_NOTE_ID, "Added later");

        final Collection<SavingsAccountTransactionData> transactions = retrieveTransactions();

        assertEquals(List.of(TRANSACTION_ID), transactions.stream().map(SavingsAccountTransactionData::getId).toList());
    }

    @Test
    void readsATransactionWithoutANote() {
        assertNull(retrieveDeposit().getNote());
    }

    private SavingsAccountTransactionData retrieveDeposit() {
        return savingsAccountTransactionReadService.retrieveSavingsTransaction(ACCOUNT_ID, TRANSACTION_ID, SAVINGS_DEPOSIT);
    }

    private Collection<SavingsAccountTransactionData> retrieveTransactions() {
        return savingsAccountTransactionReadService.retrieveAllTransactions(ACCOUNT_ID, SAVINGS_DEPOSIT);
    }

    private void insertSavingsAccount() {
        jdbcTemplate.update(
                "insert into m_savings_account (id, account_no, currency_code, currency_digits, submittedon_date, "
                        + "nominal_annual_interest_rate, interest_compounding_period_enum, interest_calculation_type_enum, "
                        + "interest_calculation_days_in_year_type_enum, created_by, created_on_utc, last_modified_by, "
                        + "last_modified_on_utc) values (?, ?, 'USD', 2, ?, 0, 1, 1, 365, ?, current_timestamp, ?, current_timestamp)",
                ACCOUNT_ID, "NOTES" + ACCOUNT_ID, DEPOSIT_DATE, APP_USER_ID, APP_USER_ID);
    }

    private void insertDeposit() {
        jdbcTemplate.update(
                "insert into m_savings_account_transaction (id, savings_account_id, office_id, transaction_type_enum, is_reversed, "
                        + "transaction_date, submitted_on_date, amount, created_by, created_on_utc, last_modified_by, "
                        + "last_modified_on_utc) values (?, ?, ?, ?, ?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                TRANSACTION_ID, ACCOUNT_ID, HEAD_OFFICE_ID, SavingsAccountTransactionType.DEPOSIT.getValue(), false, DEPOSIT_DATE,
                DEPOSIT_DATE, BigDecimal.TEN, APP_USER_ID, APP_USER_ID);
    }

    private void insertNote(final long id, final String note) {
        jdbcTemplate.update(
                "insert into m_note (id, savings_account_id, savings_account_transaction_id, note_type_enum, note, created_by, "
                        + "created_on_utc, last_modified_by, last_modified_on_utc) "
                        + "values (?, ?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                id, ACCOUNT_ID, TRANSACTION_ID, NoteType.SAVINGS_TRANSACTION.getValue(), note, APP_USER_ID, APP_USER_ID);
    }
}
