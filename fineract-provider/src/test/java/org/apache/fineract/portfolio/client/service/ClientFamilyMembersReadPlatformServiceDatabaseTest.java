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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.data.ClientFamilyMembersData;
import org.apache.fineract.portfolio.client.exception.FamilyMemberNotFoundException;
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
@Import(ClientFamilyMembersReadPlatformServiceDatabaseTest.TestConfig.class)
class ClientFamilyMembersReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long HEAD_OFFICE_ID = 1L;
    private static final long APP_USER_ID = 1L;

    private static final long CLIENT_ID = 990_631L;
    private static final long OTHER_CLIENT_ID = 990_632L;

    private static final long RELATIONSHIP_CODE_ID = 990_651L;
    private static final long MARITAL_STATUS_CODE_ID = 990_652L;
    private static final long GENDER_CODE_ID = 990_653L;
    private static final long PROFESSION_CODE_ID = 990_654L;

    private static final long RELATIONSHIP_ID = 990_661L;
    private static final long MARITAL_STATUS_ID = 990_662L;
    private static final long GENDER_ID = 990_663L;
    private static final long PROFESSION_ID = 990_664L;

    private static final long FULL_FAMILY_MEMBER_ID = 990_671L;
    private static final long MINIMAL_FAMILY_MEMBER_ID = 990_672L;
    private static final long OTHER_CLIENT_FAMILY_MEMBER_ID = 990_673L;

    private static final String RELATIONSHIP_VALUE = "Test relationship";
    private static final String MARITAL_STATUS_VALUE = "Test marital status";
    private static final String GENDER_VALUE = "Test gender";
    private static final String PROFESSION_VALUE = "Test profession";

    private final JdbcTemplate jdbcTemplate;
    private final ClientFamilyMembersReadPlatformService clientFamilyMembersReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        ClientFamilyMembersReadPlatformService clientFamilyMembersReadPlatformService(final SQLQueryFactory queryFactory) {
            return new ClientFamilyMembersReadPlatformServiceImpl(mock(PlatformSecurityContext.class), queryFactory,
                    mock(CodeValueReadPlatformService.class));
        }
    }

    @BeforeEach
    void setUp() {
        insertClient(CLIENT_ID, "Family member test client");
        insertClient(OTHER_CLIENT_ID, "Other family member test client");

        insertCodeValue(RELATIONSHIP_CODE_ID, RELATIONSHIP_ID, "FamilyMemberTestRelationship", RELATIONSHIP_VALUE);
        insertCodeValue(MARITAL_STATUS_CODE_ID, MARITAL_STATUS_ID, "FamilyMemberTestMaritalStatus", MARITAL_STATUS_VALUE);
        insertCodeValue(GENDER_CODE_ID, GENDER_ID, "FamilyMemberTestGender", GENDER_VALUE);
        insertCodeValue(PROFESSION_CODE_ID, PROFESSION_ID, "FamilyMemberTestProfession", PROFESSION_VALUE);

        insertFullFamilyMember();
        insertMinimalFamilyMember();
        insertOtherClientFamilyMember();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_family_members where id between ? and ?", FULL_FAMILY_MEMBER_ID, OTHER_CLIENT_FAMILY_MEMBER_ID);

        jdbcTemplate.update("delete from m_code_value where id between ? and ?", RELATIONSHIP_ID, PROFESSION_ID);
        jdbcTemplate.update("delete from m_code where id between ? and ?", RELATIONSHIP_CODE_ID, PROFESSION_CODE_ID);

        jdbcTemplate.update("delete from m_client where id between ? and ?", CLIENT_ID, OTHER_CLIENT_ID);
    }

    @Test
    void returnsOnlyFamilyMembersOfTheGivenClient() {
        final List<ClientFamilyMembersData> familyMembers = clientFamilyMembersReadPlatformService.getClientFamilyMembers(CLIENT_ID);

        assertEquals(List.of(FULL_FAMILY_MEMBER_ID, MINIMAL_FAMILY_MEMBER_ID),
                familyMembers.stream().map(ClientFamilyMembersData::getId).sorted().toList());
    }

    @Test
    void mapsEveryFieldOfTheFamilyMember() {
        final ClientFamilyMembersData familyMember = clientFamilyMembersReadPlatformService.getClientFamilyMember(CLIENT_ID,
                FULL_FAMILY_MEMBER_ID);

        assertEquals(FULL_FAMILY_MEMBER_ID, familyMember.getId());
        assertEquals(CLIENT_ID, familyMember.getClientId());
        assertEquals("John", familyMember.getFirstName());
        assertEquals("Michael", familyMember.getMiddleName());
        assertEquals("Doe", familyMember.getLastName());
        assertEquals("Graduate", familyMember.getQualification());
        assertEquals("9876543210", familyMember.getMobileNumber());
        assertEquals(35L, familyMember.getAge());
        assertEquals(true, familyMember.getIsDependent());

        assertEquals(RELATIONSHIP_VALUE, familyMember.getRelationship());
        assertEquals(RELATIONSHIP_ID, familyMember.getRelationshipId());

        assertEquals(MARITAL_STATUS_VALUE, familyMember.getMaritalStatus());
        assertEquals(MARITAL_STATUS_ID, familyMember.getMaritalStatusId());

        assertEquals(GENDER_VALUE, familyMember.getGender());
        assertEquals(GENDER_ID, familyMember.getGenderId());

        assertEquals(LocalDate.of(1991, 5, 15), familyMember.getDateOfBirth());

        assertEquals(PROFESSION_VALUE, familyMember.getProfession());
        assertEquals(PROFESSION_ID, familyMember.getProfessionId());
    }

    @Test
    void returnsDefaultValuesForMissingOptionalFields() {
        final ClientFamilyMembersData familyMember = clientFamilyMembersReadPlatformService.getClientFamilyMember(CLIENT_ID,
                MINIMAL_FAMILY_MEMBER_ID);

        assertEquals(MINIMAL_FAMILY_MEMBER_ID, familyMember.getId());
        assertEquals(CLIENT_ID, familyMember.getClientId());
        assertEquals("Jane", familyMember.getFirstName());

        assertNull(familyMember.getMiddleName());
        assertNull(familyMember.getLastName());
        assertNull(familyMember.getQualification());
        assertNull(familyMember.getMobileNumber());

        assertEquals(0L, familyMember.getAge());
        assertFalse(familyMember.getIsDependent());

        assertEquals(RELATIONSHIP_VALUE, familyMember.getRelationship());
        assertEquals(RELATIONSHIP_ID, familyMember.getRelationshipId());

        assertNull(familyMember.getMaritalStatus());
        assertEquals(0L, familyMember.getMaritalStatusId());

        assertNull(familyMember.getGender());
        assertEquals(0L, familyMember.getGenderId());

        assertNull(familyMember.getDateOfBirth());

        assertNull(familyMember.getProfession());
        assertEquals(0L, familyMember.getProfessionId());
    }

    @Test
    void throwsNotFoundForMissingOrAnotherClientsFamilyMember() {
        final FamilyMemberNotFoundException exception = assertThrows(FamilyMemberNotFoundException.class,
                () -> clientFamilyMembersReadPlatformService.getClientFamilyMember(CLIENT_ID, 999_999L));
        assertArrayEquals(new Object[] { 999_999L, CLIENT_ID }, exception.getDefaultUserMessageArgs());

        assertThrows(FamilyMemberNotFoundException.class,
                () -> clientFamilyMembersReadPlatformService.getClientFamilyMember(CLIENT_ID, OTHER_CLIENT_FAMILY_MEMBER_ID));
    }

    private void insertClient(final long id, final String displayName) {
        jdbcTemplate.update(
                "insert into m_client (id, account_no, office_id, display_name, created_by, created_on_utc, last_modified_by, "
                        + "last_modified_on_utc) values (?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                id, "CFM" + id, HEAD_OFFICE_ID, displayName, APP_USER_ID, APP_USER_ID);
    }

    private void insertCodeValue(final long codeId, final long valueId, final String codeName, final String value) {
        jdbcTemplate.update("insert into m_code (id, code_name, is_system_defined) values (?, ?, ?)", codeId, codeName, false);

        jdbcTemplate.update("insert into m_code_value (id, code_id, code_value, order_position, is_active, is_mandatory) "
                + "values (?, ?, ?, ?, ?, ?)", valueId, codeId, value, 1, true, false);
    }

    private void insertFullFamilyMember() {
        jdbcTemplate.update(
                "insert into m_family_members (id, client_id, firstname, middlename, lastname, qualification, "
                        + "relationship_cv_id, marital_status_cv_id, gender_cv_id, date_of_birth, age, profession_cv_id, "
                        + "mobile_number, is_dependent) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                FULL_FAMILY_MEMBER_ID, CLIENT_ID, "John", "Michael", "Doe", "Graduate", RELATIONSHIP_ID, MARITAL_STATUS_ID, GENDER_ID,
                Date.valueOf("1991-05-15"), 35, PROFESSION_ID, "9876543210", true);
    }

    private void insertMinimalFamilyMember() {
        jdbcTemplate.update("insert into m_family_members (id, client_id, firstname, relationship_cv_id) values (?, ?, ?, ?)",
                MINIMAL_FAMILY_MEMBER_ID, CLIENT_ID, "Jane", RELATIONSHIP_ID);
    }

    private void insertOtherClientFamilyMember() {
        jdbcTemplate.update("insert into m_family_members (id, client_id, firstname, relationship_cv_id) values (?, ?, ?, ?)",
                OTHER_CLIENT_FAMILY_MEMBER_ID, OTHER_CLIENT_ID, "Other client member", RELATIONSHIP_ID);
    }
}
