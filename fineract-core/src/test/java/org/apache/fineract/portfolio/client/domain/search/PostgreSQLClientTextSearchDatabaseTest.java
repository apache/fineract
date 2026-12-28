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
package org.apache.fineract.portfolio.client.domain.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.portfolio.client.domain.ClientStatus;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link PostgreSQLClientTextSearch} through the Spring proxy against a real database. Thus the
 * {@code SpringConnectionProvider} of the query factory fails here, as in production, if the search is not
 * transactional.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(PostgreSQLClientTextSearchDatabaseTest.TestConfig.class)
class PostgreSQLClientTextSearchDatabaseTest extends QuerydslDatabaseTest {

    private static final String HEAD_OFFICE = ".";
    private static final long HEAD_OFFICE_ID = 1L;
    private static final long BRANCH_OFFICE_ID = 990_601L;
    private static final String BRANCH_OFFICE = "." + BRANCH_OFFICE_ID + ".";
    private static final long NAME_MATCH_ID = 990_611L;
    private static final long NAME_AND_IDENTIFIER_MATCH_ID = 990_612L;
    private static final long IDENTIFIER_MATCH_ID = 990_613L;
    private static final long EXTERNAL_ID_MATCH_ID = 990_614L;
    private static final long NO_MATCH_ID = 990_615L;
    private static final Pageable BY_ID = PageRequest.of(0, 10, Sort.by("id"));

    private final JdbcTemplate jdbcTemplate;
    private final PostgreSQLClientTextSearch underTest;

    @Configuration
    static class TestConfig {

        @Bean
        PostgreSQLClientTextSearch postgreSQLClientTextSearch(final SQLQueryFactory queryFactory) {
            return new PostgreSQLClientTextSearch(queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("insert into m_office (id, parent_id, hierarchy, name, opening_date) values (?, ?, ?, ?, ?)", BRANCH_OFFICE_ID,
                HEAD_OFFICE_ID, BRANCH_OFFICE, "Search test office", Date.valueOf("2020-01-01"));
        insertClient(NAME_MATCH_ID, HEAD_OFFICE_ID, "Bob Trigram", null, "0611222333", ClientStatus.ACTIVE, "2026-01-15");
        insertClient(NAME_AND_IDENTIFIER_MATCH_ID, BRANCH_OFFICE_ID, "Alice TRIGRAM", null, null, ClientStatus.CLOSED, null);
        insertClient(IDENTIFIER_MATCH_ID, BRANCH_OFFICE_ID, "Dave Other", null, null, ClientStatus.ACTIVE, null);
        insertClient(EXTERNAL_ID_MATCH_ID, HEAD_OFFICE_ID, "Carol Other", "ext-trigram-1", null, ClientStatus.PENDING, null);
        insertClient(NO_MATCH_ID, HEAD_OFFICE_ID, "Erin Other", null, null, ClientStatus.ACTIVE, null);
        final Long documentTypeId = jdbcTemplate.queryForObject("select min(id) from m_code_value", Long.class);
        insertIdentifier(990_621L, NAME_AND_IDENTIFIER_MATCH_ID, documentTypeId, "Trigram-A");
        insertIdentifier(990_622L, IDENTIFIER_MATCH_ID, documentTypeId, "Trigram-B");
        insertIdentifier(990_623L, IDENTIFIER_MATCH_ID, documentTypeId, "Trigram-C");
        insertIdentifier(990_624L, NO_MATCH_ID, documentTypeId, "Passport-D");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_client_identifier where client_id between ? and ?", NAME_MATCH_ID, NO_MATCH_ID);
        jdbcTemplate.update("delete from m_client where id between ? and ?", NAME_MATCH_ID, NO_MATCH_ID);
        jdbcTemplate.update("delete from m_office where id = ?", BRANCH_OFFICE_ID);
    }

    @Test
    void returnsEachClientThatAColumnOrAnIdentifierMatchesOnce() {
        final Page<SearchedClient> page = underTest.search("tRiGrAm", BY_ID, HEAD_OFFICE, List.of());

        assertThat(page.getContent()).extracting(SearchedClient::getId).containsExactly(NAME_MATCH_ID, NAME_AND_IDENTIFIER_MATCH_ID,
                IDENTIFIER_MATCH_ID, EXTERNAL_ID_MATCH_ID);
        assertThat(page.getTotalElements()).isEqualTo(4);
    }

    @Test
    void findsAClientByAccountNumberAndMobileNumber() {
        assertThat(underTest.search("T" + NO_MATCH_ID, BY_ID, HEAD_OFFICE, null).getContent()).extracting(SearchedClient::getId)
                .containsExactly(NO_MATCH_ID);
        assertThat(underTest.search("11222", BY_ID, HEAD_OFFICE, null).getContent()).extracting(SearchedClient::getId)
                .containsExactly(NAME_MATCH_ID);
    }

    @Test
    void countsAllMatchesWhenThePageIsFull() {
        final Page<SearchedClient> first = underTest.search("trigram", PageRequest.of(0, 3), HEAD_OFFICE, List.of());
        final Page<SearchedClient> second = underTest.search("trigram", PageRequest.of(1, 3), HEAD_OFFICE, List.of());

        // without a sort, the newest client is the first
        assertThat(first.getContent()).extracting(SearchedClient::getId).containsExactly(EXTERNAL_ID_MATCH_ID, IDENTIFIER_MATCH_ID,
                NAME_AND_IDENTIFIER_MATCH_ID);
        assertThat(first.getTotalElements()).isEqualTo(4);
        assertThat(second.getContent()).extracting(SearchedClient::getId).containsExactly(NAME_MATCH_ID);
        assertThat(second.getTotalElements()).isEqualTo(4);
    }

    @Test
    void sortsTheClientsOfBothParts() {
        final Pageable byName = PageRequest.of(0, 10, Sort.by(Sort.Order.desc("displayName"), Sort.Order.asc("id")));

        assertThat(underTest.search("trigram", byName, HEAD_OFFICE, List.of()).getContent()).extracting(SearchedClient::getDisplayName)
                .containsExactly("Dave Other", "Carol Other", "Bob Trigram", "Alice TRIGRAM");
    }

    @Test
    void filtersByOfficeHierarchy() {
        final Page<SearchedClient> page = underTest.search("trigram", PageRequest.of(0, 1, Sort.by("id")), BRANCH_OFFICE, List.of());

        assertThat(page.getContent()).extracting(SearchedClient::getId).containsExactly(NAME_AND_IDENTIFIER_MATCH_ID);
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void filtersByStatus() {
        assertThat(underTest.search("trigram", BY_ID, HEAD_OFFICE, List.of(ClientStatus.ACTIVE, ClientStatus.PENDING)).getContent())
                .extracting(SearchedClient::getId).containsExactly(NAME_MATCH_ID, IDENTIFIER_MATCH_ID, EXTERNAL_ID_MATCH_ID);
    }

    @Test
    void mapsEveryColumn() {
        final SearchedClient client = underTest.search("bob trigram", BY_ID, HEAD_OFFICE, List.of()).getContent().getFirst();

        assertThat(client.getId()).isEqualTo(NAME_MATCH_ID);
        assertThat(client.getDisplayName()).isEqualTo("Bob Trigram");
        assertThat(client.getAccountNumber()).isEqualTo("T" + NAME_MATCH_ID);
        assertThat(client.getExternalId().isEmpty()).isTrue();
        assertThat(client.getOfficeId()).isEqualTo(HEAD_OFFICE_ID);
        assertThat(client.getOfficeName()).isEqualTo("Head Office");
        assertThat(client.getMobileNo()).isEqualTo("0611222333");
        assertThat(client.getStatus()).isEqualTo(ClientStatus.ACTIVE.getValue());
        assertThat(client.getActivationDate()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(client.getCreatedDate().toInstant()).isEqualTo(Instant.parse("2026-01-10T04:30:00Z"));

        final SearchedClient withExternalId = underTest.search("ext-trigram", BY_ID, HEAD_OFFICE, List.of()).getContent().getFirst();
        assertThat(withExternalId.getExternalId().getValue()).isEqualTo("ext-trigram-1");
        assertThat(withExternalId.getActivationDate()).isNull();
    }

    private void insertClient(final long id, final long officeId, final String displayName, final String externalId, final String mobileNo,
            final ClientStatus status, final String activationDate) {
        final Timestamp createdOn = Timestamp.from(Instant.parse("2026-01-10T04:30:00Z"));
        jdbcTemplate.update(
                "insert into m_client (id, account_no, office_id, display_name, external_id, mobile_no, status_enum, activation_date, "
                        + "created_on_utc, created_by, last_modified_by, last_modified_on_utc) values (?, ?, ?, ?, ?, ?, ?, ?, ?, 1, 1, ?)",
                id, "T" + id, officeId, displayName, externalId, mobileNo, status.getValue(),
                activationDate == null ? null : Date.valueOf(activationDate), createdOn, createdOn);
    }

    private void insertIdentifier(final long id, final long clientId, final Long documentTypeId, final String documentKey) {
        final Timestamp createdOn = Timestamp.from(Instant.parse("2026-01-10T04:30:00Z"));
        jdbcTemplate.update(
                "insert into m_client_identifier (id, client_id, document_type_id, document_key, created_by, last_modified_by, "
                        + "created_on_utc, last_modified_on_utc) values (?, ?, ?, ?, 1, 1, ?, ?)",
                id, clientId, documentTypeId, documentKey, createdOn, createdOn);
    }
}
