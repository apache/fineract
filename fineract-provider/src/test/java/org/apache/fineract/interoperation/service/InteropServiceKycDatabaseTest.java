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
package org.apache.fineract.interoperation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.interoperation.data.IdDocument;
import org.apache.fineract.interoperation.data.InteropKycData;
import org.apache.fineract.interoperation.data.InteropKycResponseData;
import org.apache.fineract.interoperation.data.PostalAddress;
import org.apache.fineract.interoperation.data.SubjectName;
import org.apache.fineract.interoperation.domain.InteropIdentifierRepository;
import org.apache.fineract.interoperation.exception.InteropKycDataNotFoundException;
import org.apache.fineract.interoperation.serialization.InteropDataValidator;
import org.apache.fineract.organisation.monetary.domain.ApplicationCurrencyRepository;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
import org.apache.fineract.portfolio.note.domain.NoteRepository;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountTransactionRepository;
import org.apache.fineract.portfolio.savings.service.SavingsAccountDomainService;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link InteropService#getKyc} through the Spring proxy against a real database, so the query factory's
 * {@code SpringConnectionProvider} fails here, as in production, if the method is not transactional. Checks every KYC
 * field, the joins that may find nothing, and, on MySQL and MariaDB, that it returns what the native query it replaced
 * returns.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(InteropServiceKycDatabaseTest.TestConfig.class)
class InteropServiceKycDatabaseTest extends QuerydslDatabaseTest {

    private static final long HEAD_OFFICE_ID = 1L;
    private static final long APP_USER_ID = 1L;
    private static final long GENDER_ID = 990_701L;
    private static final long COUNTRY_ID = 990_702L;
    private static final long STATE_ID = 990_703L;
    private static final long PASSPORT_ID = 990_704L;
    private static final long ADDRESS_TYPE_ID = 990_705L;
    private static final long CLIENT_ID = 990_711L;
    private static final long CLIENT_WITHOUT_GENDER_ID = 990_712L;
    private static final long CLIENT_WITHOUT_ADDRESS_ID = 990_713L;
    private static final long ADDRESS_ID = 990_721L;
    private static final long CLIENT_ADDRESS_ID = 990_731L;
    private static final long IDENTIFIER_ID = 990_741L;
    private static final String ACCOUNT_ID = "KYC-TEST-ACCOUNT";
    // the KYC query before it moved to QueryDSL, as MySQL and MariaDB received it, run here as the reference
    private static final String NATIVE_SQL = "select  country.code_value as nationality, c.date_of_birth as dateOfBirth, "
            + "c.mobile_no as contactPhone, gender.code_value as gender, c.email_address as email, kyc.code_value as idType, "
            + "ci.document_key as idNo, ci.`description` as description, country.code_value as country, a.`address_line_1`, "
            + "a.`address_line_2`, a.city, state.code_value as stateProvince, a.postal_code as postalCode, c.firstname as firstName, "
            + "c.middlename as middleName,c.lastname as lastName, c.display_name as displayName from m_client c "
            + "left join m_client_address ca on c.id=ca.client_id left join m_address a on a.id = ca.address_id "
            + "inner join m_code_value gender on gender.id=c.gender_cv_id left join m_code_value country on country.id=a.country_id "
            + "left join m_code_value state on state.id = a.state_province_id left join m_client_identifier ci on c.id=ci.client_id "
            + "left join m_code_value kyc on kyc.id = ci.document_type_id  where c.id = ?";
    private static final RowMapper<InteropKycData> NATIVE_MAPPER = (rs, rowNum) -> InteropKycData.instance(rs.getString("nationality"),
            rs.getString("dateOfBirth"), rs.getString("contactPhone"), rs.getString("gender"), rs.getString("email"),
            rs.getString("idType"), rs.getString("idNo"), rs.getString("description"), rs.getString("country"),
            rs.getString("address_line_1"), rs.getString("address_line_2"), rs.getString("city"), rs.getString("stateProvince"),
            rs.getString("postalCode"), rs.getString("firstName"), rs.getString("middleName"), rs.getString("lastName"),
            rs.getString("displayName"));

    private final JdbcTemplate jdbcTemplate;
    private final InteropService interopService;
    private final SavingsAccountRepository savingsAccountRepository;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        SavingsAccountRepository savingsAccountRepository() {
            return mock(SavingsAccountRepository.class);
        }

        @Bean
        InteropService interopService(final SavingsAccountRepository savingsAccountRepository, final SQLQueryFactory queryFactory) {
            return new InteropServiceImpl(mock(PlatformSecurityContext.class), mock(InteropDataValidator.class), savingsAccountRepository,
                    mock(SavingsAccountTransactionRepository.class), mock(ApplicationCurrencyRepository.class), mock(NoteRepository.class),
                    mock(PaymentTypeRepository.class), mock(InteropIdentifierRepository.class), mock(LoanRepositoryWrapper.class),
                    mock(SavingsAccountDomainService.class), queryFactory, mock(PortfolioCommandSourceWritePlatformService.class));
        }
    }

    @BeforeEach
    void setUp() {
        final Long genderCodeId = jdbcTemplate.queryForObject("select id from m_code where code_name = ?", Long.class, "Gender");
        insertCodeValue(GENDER_ID, genderCodeId, "KYC test female");
        insertCodeValue(COUNTRY_ID, genderCodeId, "KYC test Kenya");
        insertCodeValue(STATE_ID, genderCodeId, "KYC test Nairobi County");
        insertCodeValue(PASSPORT_ID, genderCodeId, "KYC test passport");
        insertCodeValue(ADDRESS_TYPE_ID, genderCodeId, "KYC test home");
        insertClient(CLIENT_ID, GENDER_ID, "Amina", "Wanjiru", "Otieno", "Amina W. Otieno", "254700990711", "amina.kyc@example.org",
                Date.valueOf("1990-05-17"));
        insertClient(CLIENT_WITHOUT_GENDER_ID, null, "Brian", null, "Kamau", "Brian Kamau", null, null, null);
        insertClient(CLIENT_WITHOUT_ADDRESS_ID, GENDER_ID, "Cynthia", null, "Njeri", "Cynthia Njeri", null, null, null);
        jdbcTemplate.update("insert into m_address (id, address_line_1, address_line_2, city, postal_code, country_id, state_province_id) "
                + "values (?, ?, ?, ?, ?, ?, ?)", ADDRESS_ID, "12 Moi Avenue", "Flat 4B", "Nairobi", "00100", COUNTRY_ID, STATE_ID);
        jdbcTemplate.update("insert into m_client_address (id, client_id, address_id, address_type_id, is_active) values (?, ?, ?, ?, ?)",
                CLIENT_ADDRESS_ID, CLIENT_ID, ADDRESS_ID, ADDRESS_TYPE_ID, true);
        jdbcTemplate.update("insert into m_client_identifier (id, client_id, document_type_id, document_key, description, created_by, "
                + "created_on_utc, last_modified_by, last_modified_on_utc) values (?, ?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                IDENTIFIER_ID, CLIENT_ID, PASSPORT_ID, "P990711", "Issued in Nairobi", APP_USER_ID, APP_USER_ID);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_client_identifier where id = ?", IDENTIFIER_ID);
        jdbcTemplate.update("delete from m_client_address where id = ?", CLIENT_ADDRESS_ID);
        jdbcTemplate.update("delete from m_address where id = ?", ADDRESS_ID);
        jdbcTemplate.update("delete from m_client where id between ? and ?", CLIENT_ID, CLIENT_WITHOUT_ADDRESS_ID);
        jdbcTemplate.update("delete from m_code_value where id between ? and ?", GENDER_ID, ADDRESS_TYPE_ID);
    }

    @Test
    void mapsEveryKycFieldOfTheClient() {
        final InteropKycResponseData kyc = kycOf(CLIENT_ID);

        assertEquals(
                Arrays.asList("KYC test Kenya", "1990-05-17", "254700990711", "KYC test female", "amina.kyc@example.org", "KYC test Kenya",
                        "KYC test passport", "P990711", "KYC test Kenya", "Issued in Nairobi", "12 Moi Avenue", "Flat 4B", "Nairobi",
                        "KYC test Nairobi County", "00100", "KYC test Kenya", "Amina", "Wanjiru", "Otieno", "Amina W. Otieno"),
                fields(kyc));
    }

    @Test
    void keepsTheClientWhenAddressAndIdentifierAreMissing() {
        final InteropKycResponseData kyc = kycOf(CLIENT_WITHOUT_ADDRESS_ID);

        assertEquals(Arrays.asList(null, null, null, "KYC test female", null, null, null, null, null, null, null, null, null, null, null,
                null, "Cynthia", null, "Njeri", "Cynthia Njeri"), fields(kyc));
    }

    @Test
    void findsNoKycDataForAClientWithoutGender() {
        // gender is an inner join, as in the native query, so such a client has no KYC data
        assertThrows(InteropKycDataNotFoundException.class, () -> kycOf(CLIENT_WITHOUT_GENDER_ID));
    }

    @Test
    void returnsWhatTheNativeQueryReturned() {
        assumeFalse(isPostgreSql(), "the native query used MySQL backticks, which PostgreSQL rejects");

        for (final long clientId : List.of(CLIENT_ID, CLIENT_WITHOUT_ADDRESS_ID)) {
            final InteropKycData nativeKyc = jdbcTemplate.queryForObject(NATIVE_SQL, NATIVE_MAPPER, clientId);
            assertEquals(fields(InteropKycResponseData.build(nativeKyc)), fields(kycOf(clientId)));
        }
    }

    private InteropKycResponseData kycOf(final long clientId) {
        final Client client = mock(Client.class);
        when(client.getId()).thenReturn(clientId);
        final SavingsAccount savingsAccount = mock(SavingsAccount.class);
        when(savingsAccount.getClient()).thenReturn(client);
        when(savingsAccountRepository.findByExternalId(any())).thenReturn(savingsAccount);
        return interopService.getKyc(ACCOUNT_ID);
    }

    private static List<String> fields(final InteropKycResponseData kyc) {
        final IdDocument idDocument = kyc.getIdDocument()[0];
        final PostalAddress address = kyc.getPostalAddress();
        final SubjectName name = kyc.getSubjectName();
        return Arrays.asList(kyc.getNationality(), kyc.getDateOfBirth(), kyc.getContactPhone(), kyc.getGender(), kyc.getEmailAddress(),
                kyc.getBirthCountry(), idDocument.getIdType(), idDocument.getIdNumber(), idDocument.getIssuerCountry(),
                idDocument.getOtherIdDescription(), address.getAddressLine1(), address.getAddressLine2(), address.getCity(),
                address.getStateProvince(), address.getPostalCode(), address.getCountry(), name.getFirstName(), name.getMiddleName(),
                name.getLastName(), name.getDisplayName());
    }

    private boolean isPostgreSql() {
        return jdbcTemplate.execute((ConnectionCallback<Boolean>) connection -> connection.getMetaData().getDatabaseProductName()
                .toLowerCase(Locale.ROOT).contains("postgresql"));
    }

    private void insertCodeValue(final long id, final Long codeId, final String value) {
        jdbcTemplate.update("insert into m_code_value (id, code_id, code_value, order_position) values (?, ?, ?, ?)", id, codeId, value, 0);
    }

    private void insertClient(final long id, final Long genderId, final String firstname, final String middlename, final String lastname,
            final String displayName, final String mobileNo, final String email, final Date dateOfBirth) {
        jdbcTemplate.update(
                "insert into m_client (id, account_no, office_id, firstname, middlename, lastname, display_name, mobile_no, "
                        + "email_address, date_of_birth, gender_cv_id, created_by, created_on_utc, last_modified_by, last_modified_on_utc) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                id, "KYC" + id, HEAD_OFFICE_ID, firstname, middlename, lastname, displayName, mobileNo, email, dateOfBirth, genderId,
                APP_USER_ID, APP_USER_ID);
    }
}
