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

import static org.apache.fineract.accounting.journalentry.domain.JournalEntryType.CREDIT;
import static org.apache.fineract.accounting.journalentry.domain.JournalEntryType.DEBIT;
import static org.apache.fineract.query.QAccGlAccount.accGlAccount;
import static org.apache.fineract.query.QAccGlJournalEntry.accGlJournalEntry;
import static org.apache.fineract.query.QMOffice.mOffice;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.querydsl.core.Tuple;
import com.querydsl.sql.SQLQueryFactory;
import com.querydsl.sql.dml.SQLInsertClause;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.journalentry.data.JournalEntryDataValidator;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryType;
import org.apache.fineract.accounting.journalentry.domain.OfficeOpeningBalance;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.persistence.ExtendedJpaTransactionManager;
import org.apache.fineract.infrastructure.core.persistence.visibility.VisibilityProbe;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.EclipseLinkJpaVendorAdapter;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ JournalEntryRunningBalanceUpdateServiceImpl.class, OfficeOpeningBalanceLookup.class,
        SingleOfficeOpeningBalanceDatabaseTest.TestConfig.class })
class SingleOfficeOpeningBalanceDatabaseTest extends QuerydslDatabaseTest {

    private static final long OFFICE = 325101L;
    private static final long OTHER_OFFICE = 325102L;
    private static final long ACCOUNT = 325101L;
    private static final long SECOND_ACCOUNT = ACCOUNT + 1;
    private static final long THIRD_ACCOUNT = ACCOUNT + 2;
    private static final LocalDate CUTOFF = LocalDate.of(2026, 5, 4);
    private static final BigDecimal ORGANIZATION_BALANCE = new BigDecimal("314.159265");
    private static final Timestamp ORIGINAL_AUDIT_TIME = Timestamp.valueOf("2026-01-01 12:00:00");

    private final JournalEntryRunningBalanceUpdateService service;
    private final OfficeOpeningBalanceLookup lookup;
    private final ExtendedJpaTransactionManager transactionManager;
    private final SQLQueryFactory queryFactory;

    @MockitoBean
    private PlatformSecurityContext context;
    @MockitoBean
    private OfficeRepositoryWrapper officeRepository;
    @MockitoBean
    private JournalEntryDataValidator validator;
    @MockitoBean
    private FromJsonHelper jsonHelper;
    @MockitoBean
    private DatabaseSpecificSQLGenerator sqlGenerator;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestConfig {

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(final DataSource dataSource) {
            final LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
            factory.setPersistenceUnitName("single-office-opening-balance");
            factory.setDataSource(dataSource);
            factory.setPackagesToScan(VisibilityProbe.class.getPackageName());
            factory.setJpaVendorAdapter(new EclipseLinkJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of("eclipselink.weaving", "false"));
            return factory;
        }

        @Bean
        ExtendedJpaTransactionManager transactionManager(final EntityManagerFactory entityManagerFactory) {
            final ExtendedJpaTransactionManager manager = new ExtendedJpaTransactionManager(false);
            manager.setEntityManagerFactory(entityManagerFactory);
            manager.setValidateExistingTransaction(true);
            return manager;
        }
    }

    @BeforeEach
    void setUp() {
        final AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(2L);
        when(context.authenticatedUser()).thenReturn(user);
        transaction().executeWithoutResult(status -> {
            for (final long office : List.of(OFFICE, OTHER_OFFICE)) {
                queryFactory.insert(mOffice).set(mOffice.id, office).set(mOffice.name, "Journal office " + office)
                        .set(mOffice.openingDate, Date.valueOf(CUTOFF.minusYears(1))).execute();
            }
            for (final long account : List.of(ACCOUNT, SECOND_ACCOUNT, THIRD_ACCOUNT)) {
                insertAccount(account);
            }
        });
    }

    @AfterEach
    void cleanUp() {
        transaction().executeWithoutResult(status -> {
            queryFactory.delete(accGlJournalEntry).where(accGlJournalEntry.officeId.in(OFFICE, OTHER_OFFICE)).execute();
            queryFactory.delete(accGlAccount).where(accGlAccount.id.in(ACCOUNT, SECOND_ACCOUNT, THIRD_ACCOUNT)).execute();
            queryFactory.delete(mOffice).where(mOffice.id.in(OFFICE, OTHER_OFFICE)).execute();
        });
    }

    @Test
    void usesTheHighestDailyIdAndRecalculatesOnlyTheRequestedOffice() {
        transaction().executeWithoutResult(status -> {
            entry(OFFICE, ACCOUNT, -1, "3", true, DEBIT);
            entry(OFFICE, ACCOUNT, -1, "25.123456", true, DEBIT);
            entry(OFFICE, ACCOUNT, -2, "200", true, DEBIT);
            final long otherHistory = entry(OTHER_OFFICE, ACCOUNT, -1, "100", true, DEBIT);
            final long otherPending = entry(OTHER_OFFICE, ACCOUNT, 0, "77", false, DEBIT);
            final long debit = entry(OFFICE, ACCOUNT, 0, "0", false, DEBIT);
            final long credit = entry(OFFICE, ACCOUNT, 1, "0", false, CREDIT);

            assertThat(lookup.find(OFFICE, CUTOFF)).containsExactly(balance(ACCOUNT, "25.123456"));
            recalculate();
            assertJournal(debit, "26.123456", false, 2L);
            assertJournal(credit, "25.123456", false, 2L);
            assertJournal(otherHistory, "100", true, 1L);
            assertJournal(otherPending, "77", false, 1L);
        });
    }

    @Test
    void joinsLatestDatesAcrossAccountsAndGroupsDuplicateJournalIds() {
        transaction().executeWithoutResult(status -> {
            entry(OFFICE, ACCOUNT, -3, "9", true, DEBIT);
            entry(OFFICE, ACCOUNT, -2, "10", true, DEBIT);
            entry(OFFICE, ACCOUNT, -1, "20", true, DEBIT);
            entry(OFFICE, SECOND_ACCOUNT, -2, "30", true, DEBIT);
            entry(OFFICE, THIRD_ACCOUNT, -1, "40", true, DEBIT);
            entry(OTHER_OFFICE, ACCOUNT, -3, "50", true, DEBIT);
            final long pending = entry(OFFICE, ACCOUNT, 0, "0", false, DEBIT);

            final List<OfficeOpeningBalance> rows = lookup.find(OFFICE, CUTOFF);
            assertThat(rows).hasSize(4);
            assertThat(rows.subList(0, 2)).containsExactlyInAnyOrder(balance(ACCOUNT, "20"), balance(THIRD_ACCOUNT, "40"));
            assertThat(rows.subList(2, 4)).containsExactlyInAnyOrder(balance(ACCOUNT, "10"), balance(SECOND_ACCOUNT, "30"));
            recalculate();
            assertJournal(pending, "21", false, 2L);
        });
    }

    @Test
    void handlesNullCutoffAndStartsAccountsWithoutHistoryAtZero() {
        transaction().executeWithoutResult(status -> {
            final long history = entry(OFFICE, ACCOUNT, -1, "10", true, DEBIT);
            assertThat(lookup.find(OFFICE, null)).isEmpty();
            recalculate();
            assertJournal(history, "10", true, 1L);

            final long pending = entry(OFFICE, SECOND_ACCOUNT, 0, "0", false, DEBIT);
            recalculate();
            assertJournal(pending, "1", false, 2L);
        });
    }

    @Test
    void usesCommittedHistoryOutsideACallerTransaction() {
        final long pending = transaction().execute(status -> {
            entry(OFFICE, ACCOUNT, -1, "12.345678", true, DEBIT);
            return entry(OFFICE, ACCOUNT, 0, "0", false, DEBIT);
        });
        assertThat(lookup.find(OFFICE, CUTOFF)).containsExactly(balance(ACCOUNT, "12.345678"));
        recalculate();
        transaction().executeWithoutResult(status -> assertJournal(pending, "13.345678", false, 2L));
    }

    @Test
    void readsUncommittedHistoryAndRespectsCallerCommitAndRollback() {
        final long pending = transaction().execute(status -> entry(OFFICE, ACCOUNT, 0, "0", false, DEBIT));
        transaction().executeWithoutResult(status -> {
            entry(OFFICE, ACCOUNT, -1, "20", true, DEBIT);
            recalculate();
            assertJournal(pending, "21", false, 2L);
            status.setRollbackOnly();
        });
        transaction().executeWithoutResult(status -> {
            assertJournal(pending, "0", false, 1L);
            assertThat(lookup.find(OFFICE, CUTOFF)).isEmpty();
            entry(OFFICE, ACCOUNT, -1, "30", true, DEBIT);
            recalculate();
        });
        transaction().executeWithoutResult(status -> assertJournal(pending, "31", false, 2L));
    }

    @Test
    void appliesTheGlobalLimitBeforeChoosingAnOpeningBalancePerAccount() {
        transaction().executeWithoutResult(status -> {
            final int historyDays = 100;
            final int dailyEntryAccountCount = 99;

            entry(OFFICE, ACCOUNT, -(historyDays + 1), "75", true, DEBIT);
            final long pending = entry(OFFICE, ACCOUNT, 0, "0", false, DEBIT);
            for (int index = 0; index < historyDays; index++) {
                final long markerAccount = ACCOUNT + 1000 + index;
                insertAccount(markerAccount);
                entry(OFFICE, markerAccount, -1 - index, "10", true, DEBIT);
            }
            for (int index = 0; index < dailyEntryAccountCount; index++) {
                final long account = ACCOUNT + 2000 + index;
                insertAccount(account);
                final SQLInsertClause batch = queryFactory.insert(accGlJournalEntry);
                for (int day = 1; day <= historyDays; day++) {
                    journalRow(batch, OFFICE, account, -day, "10", true, DEBIT).addBatch();
                }
                batch.execute();
            }
            final List<OfficeOpeningBalance> rows = lookup.find(OFFICE, CUTOFF);
            assertThat(rows).hasSize(10_000).extracting(OfficeOpeningBalance::accountId).doesNotContain(ACCOUNT);
            recalculate();
            assertJournal(pending, "1", false, 2L);
            status.setRollbackOnly();
        });
    }

    @Test
    void bindsTheOfficeAndCutoffInEachSubquery() {
        final Date date = Date.valueOf(CUTOFF);
        assertThat(lookup.openingBalancesQuery(OFFICE, CUTOFF).getSQL().getNullFriendlyBindings()).startsWith(OFFICE, date, OFFICE, date);
        assertThat(lookup.openingBalancesQuery(OFFICE, null).getSQL().getNullFriendlyBindings()).startsWith(OFFICE, null, OFFICE, null);
    }

    private TransactionTemplate transaction() {
        return new TransactionTemplate(transactionManager);
    }

    private void recalculate() {
        final JsonCommand command = mock(JsonCommand.class);
        final JsonObject payload = new JsonObject();
        payload.addProperty("officeId", OFFICE);
        when(command.parsedJson()).thenReturn(payload);
        when(jsonHelper.extractLongNamed("officeId", payload)).thenReturn(OFFICE);
        service.updateOfficeRunningBalance(command);
    }

    private void insertAccount(final long id) {
        queryFactory.insert(accGlAccount).set(accGlAccount.id, id).set(accGlAccount.glCode, "JE" + id)
                .set(accGlAccount.name, "Journal account " + id).set(accGlAccount.classificationEnum, GLAccountType.ASSET.getValue())
                .execute();
    }

    private long entry(final long office, final long account, final int offset, final String opening, final boolean calculated,
            final JournalEntryType type) {
        return journalRow(queryFactory.insert(accGlJournalEntry), office, account, offset, opening, calculated, type)
                .executeWithKey(accGlJournalEntry.id);
    }

    private SQLInsertClause journalRow(final SQLInsertClause insert, final long office, final long account, final int offset,
            final String opening, final boolean calculated, final JournalEntryType type) {
        final Date date = Date.valueOf(CUTOFF.plusDays(offset));
        return insert.set(accGlJournalEntry.officeId, office).set(accGlJournalEntry.accountId, account)
                .set(accGlJournalEntry.entryDate, date).set(accGlJournalEntry.submittedOnDate, date)
                .set(accGlJournalEntry.transactionId, "J" + account + "-" + offset).set(accGlJournalEntry.typeEnum, type.getValue())
                .set(accGlJournalEntry.amount, BigDecimal.ONE).set(accGlJournalEntry.officeRunningBalance, new BigDecimal(opening))
                .set(accGlJournalEntry.currencyCode, "USD").set(accGlJournalEntry.organizationRunningBalance, ORGANIZATION_BALANCE)
                .set(accGlJournalEntry.isRunningBalanceCalculated, calculated).set(accGlJournalEntry.createdBy, 1L)
                .set(accGlJournalEntry.lastModifiedBy, 1L).set(accGlJournalEntry.createdOnUtc, ORIGINAL_AUDIT_TIME)
                .set(accGlJournalEntry.lastModifiedOnUtc, ORIGINAL_AUDIT_TIME);
    }

    private static OfficeOpeningBalance balance(final long account, final String amount) {
        return new OfficeOpeningBalance(account, new BigDecimal(amount).setScale(6));
    }

    private void assertJournal(final long id, final String expected, final boolean calculated, final long auditUser) {
        final Tuple row = queryFactory
                .select(accGlJournalEntry.officeRunningBalance, accGlJournalEntry.organizationRunningBalance,
                        accGlJournalEntry.isRunningBalanceCalculated, accGlJournalEntry.lastModifiedBy, accGlJournalEntry.lastModifiedOnUtc)
                .from(accGlJournalEntry).where(accGlJournalEntry.id.eq(id)).fetchOne();
        assertThat(row).isNotNull();
        assertThat(row.get(accGlJournalEntry.officeRunningBalance)).isEqualByComparingTo(expected);
        assertThat(row.get(accGlJournalEntry.organizationRunningBalance)).isEqualByComparingTo(ORGANIZATION_BALANCE);
        assertThat(row.get(accGlJournalEntry.isRunningBalanceCalculated)).isEqualTo(calculated);
        assertThat(row.get(accGlJournalEntry.lastModifiedBy)).isEqualTo(auditUser);
        if (auditUser == 1L) {
            assertThat(row.get(accGlJournalEntry.lastModifiedOnUtc)).isEqualTo(ORIGINAL_AUDIT_TIME);
        } else {
            assertThat(row.get(accGlJournalEntry.lastModifiedOnUtc)).isAfter(ORIGINAL_AUDIT_TIME);
        }
    }
}
