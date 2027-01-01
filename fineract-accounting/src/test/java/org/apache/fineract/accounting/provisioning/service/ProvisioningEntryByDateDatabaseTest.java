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
package org.apache.fineract.accounting.provisioning.service;

import static org.apache.fineract.query.QMProvisioningHistory.mProvisioningHistory;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.accounting.provisioning.data.ProvisioningEntryData;
import org.apache.fineract.accounting.provisioning.domain.ProvisioningEntryStatus;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.Import;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@TestInstance(Lifecycle.PER_CLASS)
@Import(ProvisioningEntriesReadPlatformServiceImpl.class)
class ProvisioningEntryByDateDatabaseTest extends QuerydslDatabaseTest {

    private final ProvisioningEntriesReadPlatformService service;
    private final SQLQueryFactory queryFactory;
    private final PlatformTransactionManager transactionManager;

    @BeforeAll
    void insertFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            insertEntry(10, LocalDate.of(2025, 6, 15), 1L, 2L, true);
            insertEntry(20, LocalDate.of(2025, 7, 15), 1L, 2L, true);
        });
    }

    @AfterAll
    void deleteFixtures() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            queryFactory.delete(mProvisioningHistory).where(mProvisioningHistory.id.in(10L, 20L)).execute();
        });
    }

    @Test
    void mapsTheEntryForTheRequestedDate() {
        final ProvisioningEntryData expected = new ProvisioningEntryData().setId(10L).setJournalEntry(true)
                .setStatus(ProvisioningEntryStatus.DRAFT.toEnumOptionData()).setCreatedDate(LocalDate.of(2025, 6, 15)).setCreatedById(1L)
                .setCreatedUser("mifos").setModifiedById(2L).setModifiedUser("system");

        assertThat(service.retrieveProvisioningEntryData("2025-06-15")).isEqualTo(expected);
    }

    @Test
    @Transactional
    void mapsTheEntryForTheRequestedId() {
        final ProvisioningEntryData expected = new ProvisioningEntryData().setId(10L).setJournalEntry(true)
                .setStatus(ProvisioningEntryStatus.DRAFT.toEnumOptionData()).setCreatedDate(LocalDate.of(2025, 6, 15)).setCreatedById(1L)
                .setCreatedUser("mifos").setModifiedById(2L).setModifiedUser("system");

        assertThat(service.retrieveProvisioningEntryData(10L)).isEqualTo(expected);
    }

    @Test
    @Transactional
    void mapsApprovalAndRejectionMetadataForTheRequestedId() {
        final LocalDate createdDate = LocalDate.of(2025, 10, 15);
        final LocalDate approvedDate = LocalDate.of(2025, 10, 16);
        final LocalDate rejectedDate = LocalDate.of(2025, 10, 17);
        queryFactory.insert(mProvisioningHistory).set(mProvisioningHistory.id, 50L).set(mProvisioningHistory.journalEntryCreated, false)
                .set(mProvisioningHistory.statusEnum, ProvisioningEntryStatus.APPROVED.getValue())
                .set(mProvisioningHistory.createdDate, Date.valueOf(createdDate)).set(mProvisioningHistory.createdbyId, 1L)
                .set(mProvisioningHistory.lastmodifiedbyId, 2L).set(mProvisioningHistory.approvedbyId, 2L)
                .set(mProvisioningHistory.approvedOnDate, Date.valueOf(approvedDate)).execute();
        queryFactory.insert(mProvisioningHistory).set(mProvisioningHistory.id, 51L).set(mProvisioningHistory.journalEntryCreated, false)
                .set(mProvisioningHistory.statusEnum, ProvisioningEntryStatus.REJECTED.getValue())
                .set(mProvisioningHistory.createdDate, Date.valueOf(createdDate.plusDays(1))).set(mProvisioningHistory.createdbyId, 1L)
                .set(mProvisioningHistory.lastmodifiedbyId, 2L).set(mProvisioningHistory.rejectedbyId, 2L)
                .set(mProvisioningHistory.rejectedOnDate, Date.valueOf(rejectedDate)).execute();

        assertThat(service.retrieveProvisioningEntryData(50L)).isEqualTo(
                new ProvisioningEntryData().setId(50L).setJournalEntry(false).setStatus(ProvisioningEntryStatus.APPROVED.toEnumOptionData())
                        .setCreatedDate(createdDate).setCreatedById(1L).setCreatedUser("mifos").setModifiedById(2L)
                        .setModifiedUser("system").setApprovedById(2L).setApprovedUser("system").setApprovedOnDate(approvedDate));
        assertThat(service.retrieveProvisioningEntryData(51L)).isEqualTo(
                new ProvisioningEntryData().setId(51L).setJournalEntry(false).setStatus(ProvisioningEntryStatus.REJECTED.toEnumOptionData())
                        .setCreatedDate(createdDate.plusDays(1)).setCreatedById(1L).setCreatedUser("mifos").setModifiedById(2L)
                        .setModifiedUser("system").setRejectedById(2L).setRejectedUser("system").setRejectedOnDate(rejectedDate));
    }

    @Test
    @Transactional
    void throwsWhenTheEntryIdDoesNotExist() {
        assertThrows(IncorrectResultSizeDataAccessException.class, () -> service.retrieveProvisioningEntryData(999L));
    }

    @Test
    void findsOneEntryByMonthPrefix() {
        assertThat(service.retrieveProvisioningEntryData("2025-07")).extracting(ProvisioningEntryData::getId).isEqualTo(20L);
    }

    @Test
    void returnsNullWhenNoDateMatches() {
        assertThat(service.retrieveProvisioningEntryData("2025-08")).isNull();
    }

    @Transactional
    @ParameterizedTest
    @ValueSource(strings = { "2025", "2025-0_-15", "2025%-15", "" })
    void rejectsAPatternMatchingMultipleDatedEntries(final String pattern) {
        insertEntry(30, null, 1L, 2L, true);

        final IncorrectResultSizeDataAccessException exception = assertThrows(IncorrectResultSizeDataAccessException.class,
                () -> service.retrieveProvisioningEntryData(pattern));

        assertThat(exception.getActualSize()).isEqualTo(2);
    }

    @Test
    @Transactional
    void keepsEntriesWithMissingAuditUsersAndMapsJdbcDefaults() {
        final LocalDate createdDate = LocalDate.of(2025, 8, 15);
        final LocalDate modifiedDate = LocalDate.of(2025, 9, 15);
        insertEntry(30, createdDate, null, 2L, null);
        insertEntry(40, modifiedDate, 1L, null, true);

        assertThat(service.retrieveProvisioningEntryData("2025-08")).isEqualTo(
                new ProvisioningEntryData().setId(30L).setJournalEntry(false).setStatus(ProvisioningEntryStatus.DRAFT.toEnumOptionData())
                        .setCreatedDate(createdDate).setCreatedById(0L).setModifiedById(2L).setModifiedUser("system"));
        assertThat(service.retrieveProvisioningEntryData("2025-09")).isEqualTo(
                new ProvisioningEntryData().setId(40L).setJournalEntry(true).setStatus(ProvisioningEntryStatus.DRAFT.toEnumOptionData())
                        .setCreatedDate(modifiedDate).setCreatedById(1L).setCreatedUser("mifos").setModifiedById(0L));
    }

    @Test
    void returnsNullForANullDatePrefix() {
        assertThat(service.retrieveProvisioningEntryData((String) null)).isNull();
    }

    @Test
    void matchesTheEscapedDateSeparator() {
        assertThat(service.retrieveProvisioningEntryData("2025\\-06")).extracting(ProvisioningEntryData::getId).isEqualTo(10L);
    }

    @ParameterizedTest
    @ValueSource(strings = { "2025\\_%", "2025-06\\" })
    void treatsEscapedWildcardsAsLiteralCharacters(final String prefix) {
        assertThat(service.retrieveProvisioningEntryData(prefix)).isNull();
    }

    private void insertEntry(final long id, final LocalDate createdDate, final Long createdBy, final Long modifiedBy,
            final Boolean journalEntryCreated) {
        queryFactory.insert(mProvisioningHistory).set(mProvisioningHistory.id, id)
                .set(mProvisioningHistory.journalEntryCreated, journalEntryCreated)
                .set(mProvisioningHistory.createdDate, createdDate == null ? null : Date.valueOf(createdDate))
                .set(mProvisioningHistory.createdbyId, createdBy).set(mProvisioningHistory.lastmodifiedbyId, modifiedBy).execute();
    }
}
