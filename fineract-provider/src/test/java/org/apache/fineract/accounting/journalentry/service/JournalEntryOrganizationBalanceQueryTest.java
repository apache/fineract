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
package org.apache.fineract.accounting.journalentry.service;

import static org.apache.fineract.query.QAccGlAccount.accGlAccount;
import static org.apache.fineract.query.QAccGlJournalEntry.accGlJournalEntry;
import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.annotation.Transactional;

@Transactional
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
class JournalEntryOrganizationBalanceQueryTest extends QuerydslDatabaseTest {

    private static final long ACCOUNT_A = 991_101L;
    private static final long ACCOUNT_B = 991_102L;
    private static final long ACCOUNT_C = 991_103L;
    private static final LocalDate EARLIER = LocalDate.of(2026, 4, 1);
    private static final LocalDate LATER = EARLIER.plusDays(1);
    private static final LocalDate CUTOFF = LATER.plusDays(1);

    private final SQLQueryFactory queryFactory;
    private JournalEntryRunningBalanceUpdateServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new JournalEntryRunningBalanceUpdateServiceImpl(null, queryFactory, null, null, null, null, null);
        for (long accountId : new long[] { ACCOUNT_A, ACCOUNT_B, ACCOUNT_C }) {
            final String code = "ORG-" + accountId;
            queryFactory.insert(accGlAccount).set(accGlAccount.id, accountId).set(accGlAccount.glCode, code).set(accGlAccount.name, code)
                    .set(accGlAccount.accountUsage, 1).set(accGlAccount.classificationEnum, 1).set(accGlAccount.disabled, false)
                    .set(accGlAccount.manualJournalEntriesAllowed, true).execute();
        }
        insertEntry(991_201L, ACCOUNT_A, LATER, "12.345678");
        insertEntry(991_202L, ACCOUNT_A, LATER, "23.456789");
        // A larger id on an earlier date must not override the latest dated balance.
        insertEntry(991_203L, ACCOUNT_A, EARLIER, "99.000000");
        insertEntry(991_204L, ACCOUNT_B, EARLIER, "-4.125000");
        insertEntry(991_205L, ACCOUNT_B, EARLIER, "0.000000");
        insertEntry(991_206L, ACCOUNT_A, CUTOFF, "500.000000");
        insertEntry(991_207L, ACCOUNT_C, CUTOFF, "600.000000");
        insertEntry(991_208L, ACCOUNT_C, CUTOFF.plusDays(1), "-700.125000");
    }

    @Test
    void usesEntryDateBeforeIdAndKeepsTheHighestIdOnTheSameDate() {
        assertThat(service.findOrganizationRunningBalances(CUTOFF))
                .isEqualTo(Map.of(ACCOUNT_A, new BigDecimal("23.456789"), ACCOUNT_B, new BigDecimal("0.000000")));
    }

    @Test
    void excludesEntriesOnTheCutoffDate() {
        assertThat(service.findOrganizationRunningBalances(LATER))
                .isEqualTo(Map.of(ACCOUNT_A, new BigDecimal("99.000000"), ACCOUNT_B, new BigDecimal("0.000000")));
    }

    @Test
    void includesAnAccountOnceItsFirstEntryIsBeforeTheCutoff() {
        assertThat(service.findOrganizationRunningBalances(CUTOFF.plusDays(1))).isEqualTo(Map.of(ACCOUNT_A, new BigDecimal("500.000000"),
                ACCOUNT_B, new BigDecimal("0.000000"), ACCOUNT_C, new BigDecimal("600.000000")));
    }

    @Test
    void retainsNegativeBalances() {
        assertThat(service.findOrganizationRunningBalances(CUTOFF.plusDays(2))).isEqualTo(Map.of(ACCOUNT_A, new BigDecimal("500.000000"),
                ACCOUNT_B, new BigDecimal("0.000000"), ACCOUNT_C, new BigDecimal("-700.125000")));
    }

    @Test
    void returnsAnEmptyMapBeforeAnyEntry() {
        assertThat(service.findOrganizationRunningBalances(EARLIER)).isEmpty();
        assertThat(service.findOrganizationRunningBalances(null)).isEmpty();
    }

    private void insertEntry(long id, long accountId, LocalDate day, String amount) {
        final Date date = Date.valueOf(day);
        final Timestamp timestamp = Timestamp.valueOf(day.atStartOfDay());
        queryFactory.insert(accGlJournalEntry).set(accGlJournalEntry.id, id).set(accGlJournalEntry.accountId, accountId)
                .set(accGlJournalEntry.officeId, 1L).set(accGlJournalEntry.currencyCode, "USD")
                .set(accGlJournalEntry.transactionId, "ORG-" + id).set(accGlJournalEntry.entryDate, date)
                .set(accGlJournalEntry.submittedOnDate, date).set(accGlJournalEntry.typeEnum, 2)
                .set(accGlJournalEntry.amount, BigDecimal.ONE).set(accGlJournalEntry.organizationRunningBalance, new BigDecimal(amount))
                .set(accGlJournalEntry.createdBy, 1L).set(accGlJournalEntry.lastModifiedBy, 1L)
                .set(accGlJournalEntry.createdOnUtc, timestamp).set(accGlJournalEntry.lastModifiedOnUtc, timestamp).execute();
    }
}
