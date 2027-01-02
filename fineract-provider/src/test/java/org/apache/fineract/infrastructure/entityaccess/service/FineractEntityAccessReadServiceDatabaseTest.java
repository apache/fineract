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
package org.apache.fineract.infrastructure.entityaccess.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.domain.JdbcSupport;
import org.apache.fineract.infrastructure.entityaccess.data.FineractEntityToEntityMappingData;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelation;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelationRepository;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityRelationRepositoryWrapper;
import org.apache.fineract.infrastructure.entityaccess.domain.FineractEntityToEntityMappingRepository;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;

/**
 * Runs {@link FineractEntityAccessReadService#retrieveEntityToEntityMappings} through the Spring proxy against a real
 * database, so the query factory's {@code SpringConnectionProvider} fails here, as in production, if the method is not
 * transactional, and checks that it returns what the native query it replaced returns.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(FineractEntityAccessReadServiceDatabaseTest.TestConfig.class)
class FineractEntityAccessReadServiceDatabaseTest extends QuerydslDatabaseTest {

    // seeded in m_entity_relation, m_office and m_role by the tenant changelog
    private static final long OFFICE_TO_LOAN_PRODUCTS = 1L;
    private static final long ROLE_TO_SAVINGS_PRODUCTS = 5L;
    private static final long HEAD_OFFICE_ID = 1L;
    private static final long SUPER_USER_ROLE_ID = 1L;

    private static final long LOAN_PRODUCT_ID = 991_901L;
    private static final long OTHER_LOAN_PRODUCT_ID = 991_902L;
    // no savings product has this id, so the mapping has no to_name
    private static final long MISSING_SAVINGS_PRODUCT_ID = 991_903L;
    private static final long OFFICE_MAPPING_ID = 991_911L;
    private static final long OTHER_OFFICE_MAPPING_ID = 991_912L;
    private static final long ROLE_MAPPING_ID = 991_913L;

    // the mapping query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SQL = """
            select eem.id as mapId, eem.rel_id as relId, eem.from_id as from_id, eem.to_id as to_id,
            eem.start_date as startDate, eem.end_date as endDate,
            case er.code_name when 'office_access_to_loan_products' then o.name
            when 'office_access_to_savings_products' then o.name when 'office_access_to_fees/charges' then o.name
            when 'role_access_to_loan_products' then r.name when 'role_access_to_savings_products' then r.name end as from_name,
            case er.code_name when 'office_access_to_loan_products' then lp.name
            when 'office_access_to_savings_products' then sp.name when 'office_access_to_fees/charges' then charge.name
            when 'role_access_to_loan_products' then lp.name when 'role_access_to_savings_products' then sp.name end as to_name,
            er.code_name
            from m_entity_to_entity_mapping eem
            join m_entity_relation er on eem.rel_id = er.id
            left join m_office o on er.from_entity_type = 1 and eem.from_id = o.id
            left join m_role r on er.from_entity_type = 5 and eem.from_id = r.id
            left join m_product_loan lp on er.to_entity_type = 2 and eem.to_id = lp.id
            left join m_savings_product sp on er.to_entity_type = 3 and eem.to_id = sp.id
            left join m_charge charge on er.to_entity_type = 4 and eem.to_id = charge.id
            where er.id = ? and ( ? = 0 or from_id = ? ) and ( ? = 0 or to_id = ? ) order by eem.id""";

    private static final RowMapper<FineractEntityToEntityMappingData> NATIVE_MAPPER = (rs, rowNum) -> FineractEntityToEntityMappingData
            .getRelatedEntities(rs.getLong("mapId"), rs.getLong("relId"), rs.getLong("from_id"), rs.getLong("to_id"),
                    JdbcSupport.getLocalDate(rs, "startDate"), JdbcSupport.getLocalDate(rs, "endDate"), rs.getString("from_name"),
                    rs.getString("to_name"));

    private final JdbcTemplate jdbcTemplate;
    private final FineractEntityAccessReadService fineractEntityAccessReadService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        FineractEntityAccessReadService fineractEntityAccessReadService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            final Map<Long, String> codeNames = Map.of(OFFICE_TO_LOAN_PRODUCTS, "office_access_to_loan_products", ROLE_TO_SAVINGS_PRODUCTS,
                    "role_access_to_savings_products");
            final FineractEntityRelationRepository relations = mock(FineractEntityRelationRepository.class);
            when(relations.findById(anyLong())).thenAnswer(
                    invocation -> Optional.of(new FineractEntityRelation().setCodeName(codeNames.get(invocation.getArgument(0)))));

            final Office office = mock(Office.class);
            when(office.getHierarchy()).thenReturn(".");
            final AppUser user = mock(AppUser.class);
            when(user.getOffice()).thenReturn(office);
            final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
            when(context.authenticatedUser()).thenReturn(user);
            final OfficeRepository offices = mock(OfficeRepository.class);
            when(offices.findIdsByHierarchyLike(anyString())).thenReturn(List.of(HEAD_OFFICE_ID));

            return new FineractEntityAccessReadServiceImpl(context, jdbcTemplate, mock(FineractEntityRelationRepositoryWrapper.class),
                    relations, mock(FineractEntityToEntityMappingRepository.class), offices, mock(OfficeRepositoryWrapper.class),
                    queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        insertLoanProduct(LOAN_PRODUCT_ID, "Entity access test loan", "EA1");
        insertLoanProduct(OTHER_LOAN_PRODUCT_ID, "Entity access test loan 2", "EA2");
        insertMapping(OFFICE_MAPPING_ID, OFFICE_TO_LOAN_PRODUCTS, HEAD_OFFICE_ID, LOAN_PRODUCT_ID, LocalDate.of(2026, 1, 2),
                LocalDate.of(2026, 12, 31));
        insertMapping(OTHER_OFFICE_MAPPING_ID, OFFICE_TO_LOAN_PRODUCTS, HEAD_OFFICE_ID, OTHER_LOAN_PRODUCT_ID, null, null);
        insertMapping(ROLE_MAPPING_ID, ROLE_TO_SAVINGS_PRODUCTS, SUPER_USER_ROLE_ID, MISSING_SAVINGS_PRODUCT_ID, null, null);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_entity_to_entity_mapping where id in (?, ?, ?)", OFFICE_MAPPING_ID, OTHER_OFFICE_MAPPING_ID,
                ROLE_MAPPING_ID);
        jdbcTemplate.update("delete from m_product_loan where id in (?, ?)", LOAN_PRODUCT_ID, OTHER_LOAN_PRODUCT_ID);
    }

    @Test
    void returnsWhatTheNativeQueryReturnsForEveryFilter() {
        for (final long relationId : List.of(OFFICE_TO_LOAN_PRODUCTS, ROLE_TO_SAVINGS_PRODUCTS)) {
            for (final long[] filter : List.of(new long[] { 0L, 0L }, new long[] { HEAD_OFFICE_ID, 0L }, new long[] { 0L, LOAN_PRODUCT_ID },
                    new long[] { HEAD_OFFICE_ID, OTHER_LOAN_PRODUCT_ID }, new long[] { SUPER_USER_ROLE_ID, MISSING_SAVINGS_PRODUCT_ID },
                    new long[] { 999_999L, 0L })) {
                final List<FineractEntityToEntityMappingData> expected = jdbcTemplate.query(NATIVE_SQL, NATIVE_MAPPER, relationId,
                        filter[0], filter[0], filter[1], filter[1]);
                final Collection<FineractEntityToEntityMappingData> actual = fineractEntityAccessReadService
                        .retrieveEntityToEntityMappings(relationId, filter[0], filter[1]);
                assertThat(actual).as("relation %d, fromId %d, toId %d", relationId, filter[0], filter[1])
                        .containsExactlyInAnyOrderElementsOf(expected);
            }
        }
    }

    @Test
    void mapsAnOfficeToLoanProductMappingWithBothNames() {
        final String headOfficeName = jdbcTemplate.queryForObject("select name from m_office where id = ?", String.class, HEAD_OFFICE_ID);

        final Collection<FineractEntityToEntityMappingData> mappings = fineractEntityAccessReadService
                .retrieveEntityToEntityMappings(OFFICE_TO_LOAN_PRODUCTS, HEAD_OFFICE_ID, LOAN_PRODUCT_ID);

        assertThat(mappings).hasSize(1);
        final FineractEntityToEntityMappingData mapping = mappings.iterator().next();
        assertEquals(OFFICE_MAPPING_ID, mapping.getMapId());
        assertEquals(OFFICE_TO_LOAN_PRODUCTS, mapping.getRelationId());
        assertEquals(HEAD_OFFICE_ID, mapping.getFromId());
        assertEquals(LOAN_PRODUCT_ID, mapping.getToId());
        assertEquals(LocalDate.of(2026, 1, 2), mapping.getStartDate());
        assertEquals(LocalDate.of(2026, 12, 31), mapping.getEndDate());
        assertEquals(headOfficeName, mapping.getFromEntity());
        assertEquals("Entity access test loan", mapping.getToEntity());
    }

    @Test
    void mapsARoleToSavingsProductMappingWithTheRoleName() {
        final String roleName = jdbcTemplate.queryForObject("select name from m_role where id = ?", String.class, SUPER_USER_ROLE_ID);

        final Collection<FineractEntityToEntityMappingData> mappings = fineractEntityAccessReadService
                .retrieveEntityToEntityMappings(ROLE_TO_SAVINGS_PRODUCTS, 0L, 0L);

        assertThat(mappings).extracting(FineractEntityToEntityMappingData::getMapId).containsExactly(ROLE_MAPPING_ID);
        final FineractEntityToEntityMappingData mapping = mappings.iterator().next();
        assertEquals(roleName, mapping.getFromEntity());
        // the savings product does not exist, so the left join leaves its name empty, as before
        assertNull(mapping.getToEntity());
        assertNull(mapping.getStartDate());
        assertNull(mapping.getEndDate());
    }

    private void insertMapping(final long id, final long relationId, final long fromId, final long toId, final LocalDate startDate,
            final LocalDate endDate) {
        jdbcTemplate.update(
                "insert into m_entity_to_entity_mapping (id, rel_id, from_id, to_id, start_date, end_date) values (?, ?, ?, ?, ?, ?)", id,
                relationId, fromId, toId, startDate, endDate);
    }

    private void insertLoanProduct(final long id, final String name, final String shortName) {
        jdbcTemplate.update("""
                insert into m_product_loan (
                    id, short_name, currency_code, currency_digits, name,
                    is_linked_to_floating_interest_rates, allow_variabe_installments,
                    interest_method_enum, interest_calculated_in_period_enum,
                    allow_partial_period_interest_calcualtion, repay_every,
                    repayment_period_frequency_enum, number_of_repayments,
                    amortization_method_enum, accounting_type,
                    include_in_borrower_cycle, use_borrower_cycle, allow_multiple_disbursals,
                    days_in_month_enum, days_in_year_enum, interest_recalculation_enabled,
                    hold_guarantee_funds, principal_threshold_for_last_installment,
                    account_moves_out_of_npa_only_on_arrears_completion,
                    can_define_fixed_emi_amount, can_use_for_topup, is_equal_amortization,
                    disallow_expected_disbursements, allow_approved_disbursed_amounts_over_applied,
                    loan_transaction_strategy_code, loan_transaction_strategy_name,
                    enable_down_payment, enable_installment_level_delinquency,
                    enable_accrual_activity_posting, enable_income_capitalization,
                    enable_buy_down_fee, allow_full_term_for_tranche,
                    enable_charge_amortization, enable_auto_repayment_for_down_payment,
                    repayment_start_date_type_enum, loan_schedule_type,
                    loan_schedule_processing_type, interest_recognition_on_disbursement_date,
                    is_merchant_buy_down_fee
                ) values (
                    ?, ?, 'USD', 2, ?,
                    false, false,
                    0, 1,
                    false, 1,
                    2, 4,
                    1, 1,
                    false, false, false,
                    1, 1, false,
                    false, ?,
                    false,
                    false, false, false,
                    false, false,
                    'mifos-standard-strategy', 'Mifos style',
                    false, false,
                    false, false,
                    false, false,
                    false, false,
                    1, 'CUMULATIVE',
                    'HORIZONTAL', false,
                    false
                )""", id, shortName, name, BigDecimal.ZERO);
    }
}
