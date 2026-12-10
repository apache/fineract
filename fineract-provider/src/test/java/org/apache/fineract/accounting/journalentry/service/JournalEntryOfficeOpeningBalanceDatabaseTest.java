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
import static org.apache.fineract.query.QMOffice.mOffice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.dml.SQLInsertClause;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.journalentry.data.JournalEntryDataValidator;
import org.apache.fineract.accounting.journalentry.data.OfficeOpeningBalance;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ JournalEntryRunningBalanceUpdateServiceImpl.class, JournalEntryOfficeOpeningBalanceDatabaseTest.DatabaseConfiguration.class })
class JournalEntryOfficeOpeningBalanceDatabaseTest extends QuerydslDatabaseTest {

    private static final LocalDate CUTOFF = LocalDate.of(2026, 1, 5);
    private static final Timestamp AUDIT_TIME = Timestamp.valueOf("2020-01-01 00:00:00");
    private static final BigDecimal AMOUNT = new BigDecimal("1.25");
    private static final long OFFICE = 57001L;
    private static final long ACCOUNT = 57001L;
    private static final long ENTRY = 57001L;
    private static final long USER = 1L;
    private static final long SYSTEM_USER = 2L;

    private final JournalEntryRunningBalanceUpdateServiceImpl service;
    private final SQLQueryFactory queries;
    private final PlatformTransactionManager transactionManager;

    @MockitoBean
    private PlatformSecurityContext security;
    @MockitoBean
    private OfficeRepositoryWrapper offices;
    @MockitoBean
    private FromJsonHelper json;
    @MockitoBean
    private JournalEntryDataValidator validator;

    @BeforeEach
    void authenticate() {
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(USER);
        when(security.authenticatedUser()).thenReturn(user);
    }

    @Test
    @Transactional
    void returnsDailyWinnersOnlyOnDatesThatAreLatestForAnOfficeAndAccount() {
        prepareJournalHistory();

        final List<OfficeOpeningBalance> balances = service.officeOpeningBalances(CUTOFF);

        assertThat(balances).hasSize(4);
        assertThat(balances.subList(0, 2)).containsExactlyInAnyOrder(new OfficeOpeningBalance(OFFICE, ACCOUNT, new BigDecimal("52.123456")),
                new OfficeOpeningBalance(OFFICE, ACCOUNT + 1, new BigDecimal("80.000000")));
        assertThat(balances.subList(2, 4)).containsExactlyInAnyOrder(new OfficeOpeningBalance(OFFICE, ACCOUNT, new BigDecimal("10.000000")),
                new OfficeOpeningBalance(OFFICE + 1, ACCOUNT, new BigDecimal("30.000000")));
        assertThat(service.officeOpeningBalances(null)).isEmpty();
    }

    @Test
    @Transactional
    void recalculatesOfficeAndOrganizationBalancesFromTheirOpeningBalances() {
        prepareJournalHistory();

        service.updateRunningBalance();

        assertBalances(5, "53.373456", "151.25", true);
        assertBalances(6, "28.75", "150", true);
        assertBalances(7, "1.25", "251.25", true);
    }

    @Test
    @Transactional
    void leavesCalculatedEntriesUntouchedWhenThereAreNoPendingPostings() {
        office(OFFICE);
        account(queries.insert(accGlAccount), ACCOUNT).execute();
        entry(0, OFFICE, ACCOUNT, CUTOFF, true, 42, 105);
        final Tuple originalAudit = lastModification();
        assertThat(originalAudit.get(accGlJournalEntry.lastModifiedBy)).isEqualTo(SYSTEM_USER);

        service.updateRunningBalance();

        assertBalances(0, "42", "105", true);
        assertThat(lastModification()).isEqualTo(originalAudit);
    }

    @Test
    @Transactional
    void appliesOneLimitAcrossBothOfficesBeforeSeedingTheOldestPair() {
        office(OFFICE);
        office(OFFICE + 1);
        final int pairCount = 10_001;
        final long oldestAccountId = ACCOUNT + 1;
        for (int start = 0; start < pairCount; start += 500) {
            final SQLInsertClause accounts = queries.insert(accGlAccount);
            final SQLInsertClause entries = queries.insert(accGlJournalEntry);
            for (int i = start; i < Math.min(start + 500, pairCount); i++) {
                final long accountId = ACCOUNT + i;
                account(accounts, accountId).addBatch();
                final long officeId = OFFICE + (i % 2);
                final LocalDate entryDate = CUTOFF.minusDays(accountId == oldestAccountId ? pairCount + 1 : pairCount - i);
                journal(entries, i, officeId, accountId, entryDate, true, BigDecimal.valueOf(42), 84, JournalEntryType.DEBIT).addBatch();
            }
            accounts.execute();
            entries.execute();
        }
        entry(pairCount, OFFICE, ACCOUNT, CUTOFF, false, 999, 999);
        entry(pairCount + 1, OFFICE + 1, oldestAccountId, CUTOFF, false, 999, 999);

        service.updateRunningBalance();

        assertBalances(pairCount, "43.25", "85.25", true);
        assertBalances(pairCount + 1, "1.25", "1.25", true);
    }

    @Test
    void usesTheCallersUncommittedHistoryAndFollowsItsCommitAndRollback() {
        final TransactionTemplate transactions = new TransactionTemplate(transactionManager);
        transactions.executeWithoutResult(status -> {
            office(OFFICE);
            account(queries.insert(accGlAccount), ACCOUNT).execute();
            entry(0, OFFICE, ACCOUNT, CUTOFF.minusDays(1), true, 42, 105);
            entry(1, OFFICE, ACCOUNT, CUTOFF, false, 999, 999);
            service.updateRunningBalance();
            assertBalances(1, "43.25", "106.25", true);
        });
        try {
            transactions.executeWithoutResult(status -> {
                assertBalances(1, "43.25", "106.25", true);
                entry(2, OFFICE, ACCOUNT, CUTOFF.plusDays(1), false, 999, 999);
            });
            transactions.executeWithoutResult(status -> {
                service.updateRunningBalance();
                assertBalances(2, "44.50", "107.50", true);
                status.setRollbackOnly();
            });
            transactions.executeWithoutResult(status -> assertBalances(2, "999", "999", false));
        } finally {
            transactions.executeWithoutResult(status -> {
                queries.delete(accGlJournalEntry)
                        .where(accGlJournalEntry.officeId.eq(OFFICE), accGlJournalEntry.id.between(ENTRY, ENTRY + 2)).execute();
                queries.delete(accGlAccount).where(accGlAccount.id.eq(ACCOUNT)).execute();
                queries.delete(mOffice).where(mOffice.id.eq(OFFICE)).execute();
            });
        }
    }

    private void prepareJournalHistory() {
        office(OFFICE);
        office(OFFICE + 1);
        account(queries.insert(accGlAccount), ACCOUNT).execute();
        account(queries.insert(accGlAccount), ACCOUNT + 1).execute();
        final LocalDate latest = CUTOFF.minusDays(1);
        final LocalDate earlier = CUTOFF.minusDays(2);
        entry(0, OFFICE, ACCOUNT, latest, true, 50, 140);
        final BigDecimal openingBalance = new BigDecimal("52.123456");
        journal(queries.insert(accGlJournalEntry), 1, OFFICE, ACCOUNT, latest, true, openingBalance, 150, JournalEntryType.DEBIT).execute();
        entry(2, OFFICE, ACCOUNT + 1, latest, true, 80, 250);
        entry(3, OFFICE, ACCOUNT, earlier, true, 10, 65);
        entry(4, OFFICE + 1, ACCOUNT, earlier, true, 30, 77);
        entry(5, OFFICE, ACCOUNT, CUTOFF, false, 999, 999);
        journal(queries.insert(accGlJournalEntry), 6, OFFICE + 1, ACCOUNT, CUTOFF, false, BigDecimal.valueOf(999), 999,
                JournalEntryType.CREDIT).execute();
        entry(7, OFFICE + 1, ACCOUNT + 1, CUTOFF.plusDays(1), false, 999, 999);
        entry(8, OFFICE, ACCOUNT, CUTOFF.minusDays(3), true, 7, 45);
    }

    private void assertBalances(final long index, final String officeBalance, final String organizationBalance, final boolean calculated) {
        final Tuple row = queries
                .select(accGlJournalEntry.officeRunningBalance, accGlJournalEntry.organizationRunningBalance,
                        accGlJournalEntry.isRunningBalanceCalculated)
                .from(accGlJournalEntry).where(accGlJournalEntry.id.eq(ENTRY + index)).fetchOne();
        assertThat(row).isNotNull();
        assertThat(row.get(accGlJournalEntry.officeRunningBalance)).isEqualByComparingTo(officeBalance);
        assertThat(row.get(accGlJournalEntry.organizationRunningBalance)).isEqualByComparingTo(organizationBalance);
        assertThat(row.get(accGlJournalEntry.isRunningBalanceCalculated)).isEqualTo(calculated);
    }

    private Tuple lastModification() {
        return queries.select(accGlJournalEntry.lastModifiedBy, accGlJournalEntry.lastModifiedOnUtc).from(accGlJournalEntry)
                .where(accGlJournalEntry.id.eq(ENTRY)).fetchOne();
    }

    private void office(final long id) {
        queries.insert(mOffice).set(mOffice.id, id).set(mOffice.name, "Journal office " + id).set(mOffice.hierarchy, "." + id + ".")
                .set(mOffice.openingDate, Date.valueOf("1990-01-01")).execute();
    }

    private SQLInsertClause account(final SQLInsertClause insert, final long id) {
        return insert.set(accGlAccount.id, id).set(accGlAccount.name, "Journal account " + id).set(accGlAccount.glCode, "J" + id)
                .set(accGlAccount.classificationEnum, GLAccountType.ASSET.getValue());
    }

    private void entry(final long index, final long office, final long account, final LocalDate date, final boolean calculated,
            final int officeBalance, final int organizationBalance) {
        journal(queries.insert(accGlJournalEntry), index, office, account, date, calculated, BigDecimal.valueOf(officeBalance),
                organizationBalance, JournalEntryType.DEBIT).execute();
    }

    private SQLInsertClause journal(final SQLInsertClause insert, final long index, final long office, final long account,
            final LocalDate date, final boolean calculated, final BigDecimal officeBalance, final int organizationBalance,
            final JournalEntryType type) {
        return insert.set(accGlJournalEntry.id, ENTRY + index).set(accGlJournalEntry.officeId, office)
                .set(accGlJournalEntry.accountId, account).set(accGlJournalEntry.entryDate, Date.valueOf(date))
                .set(accGlJournalEntry.submittedOnDate, Date.valueOf(date)).set(accGlJournalEntry.typeEnum, type.getValue())
                .set(accGlJournalEntry.amount, AMOUNT).set(accGlJournalEntry.currencyCode, "USD")
                .set(accGlJournalEntry.transactionId, "journal-" + index).set(accGlJournalEntry.isRunningBalanceCalculated, calculated)
                .set(accGlJournalEntry.officeRunningBalance, officeBalance)
                .set(accGlJournalEntry.organizationRunningBalance, BigDecimal.valueOf(organizationBalance))
                .set(accGlJournalEntry.createdBy, USER).set(accGlJournalEntry.lastModifiedBy, SYSTEM_USER)
                .set(accGlJournalEntry.createdOnUtc, AUDIT_TIME).set(accGlJournalEntry.lastModifiedOnUtc, AUDIT_TIME);
    }

    @TestConfiguration(proxyBeanMethods = false)
    @Import(DatabaseTypeResolver.class)
    static class DatabaseConfiguration {

        @Bean
        DatabaseSpecificSQLGenerator sqlGenerator(final DatabaseTypeResolver resolver) {
            return new DatabaseSpecificSQLGenerator(resolver, mock(RoutingDataSource.class));
        }
    }
}
