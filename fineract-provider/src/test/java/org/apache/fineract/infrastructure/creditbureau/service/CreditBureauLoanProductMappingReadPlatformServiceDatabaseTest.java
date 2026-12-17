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
package org.apache.fineract.infrastructure.creditbureau.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.creditbureau.data.CreditBureauLoanProductMappingData;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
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
 * Runs {@link CreditBureauLoanProductMappingReadPlatformService#readCreditBureauLoanProductMapping} through the Spring
 * proxy against a real database, so the query factory's {@code SpringConnectionProvider} fails here, as in production,
 * if the method is not transactional, and checks that it returns what the native query it replaced returns.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(CreditBureauLoanProductMappingReadPlatformServiceDatabaseTest.TestConfig.class)
class CreditBureauLoanProductMappingReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long BUREAU_ID = 991_801L;
    private static final long ORG_BUREAU_ID = 991_811L;
    private static final long FIRST_LOAN_PRODUCT_ID = 991_821L;
    private static final long SECOND_LOAN_PRODUCT_ID = 991_822L;
    private static final long FIRST_MAPPING_ID = 991_831L;
    private static final long SECOND_MAPPING_ID = 991_832L;

    // the list query before it moved to QueryDSL, run here as the reference
    private static final String NATIVE_SQL = "select cblp.id as mappingId, cblp.organisation_creditbureau_id as orgcbId,"
            + "orgcb.alias as alias,concat( cb.product,' - ' ,cb.name,' - ',cb.country) as creditbureau,"
            + "cblp.loan_product_id as lpId,lp.name as loan_product_name,cblp.is_creditcheck_mandatory as crCheck,"
            + "cblp.skip_creditcheck_in_failure as skipcheck,cblp.stale_period as staleperiod,cblp.is_active as isActive from"
            + " m_creditbureau_loanproduct_mapping cblp, m_organisation_creditbureau orgcb,m_product_loan lp,m_creditbureau cb"
            + " where cblp.organisation_creditbureau_id=orgcb.id and cblp.loan_product_id=lp.id and orgcb.creditbureau_id=cb.id"
            + " order by cblp.id";

    private static final RowMapper<CreditBureauLoanProductMappingData> NATIVE_MAPPER = (rs, rowNum) -> CreditBureauLoanProductMappingData
            .instance(rs.getLong("mappingId"), rs.getLong("orgcbId"), rs.getString("alias"), rs.getString("creditbureau"),
                    rs.getString("loan_product_name"), rs.getLong("lpId"), rs.getBoolean("crCheck"), rs.getBoolean("skipcheck"),
                    rs.getInt("staleperiod"), rs.getBoolean("isActive"));

    private final JdbcTemplate jdbcTemplate;
    private final CreditBureauLoanProductMappingReadPlatformService creditBureauLoanProductMappingReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        CreditBureauLoanProductMappingReadPlatformService creditBureauLoanProductMappingReadPlatformService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new CreditBureauLoanProductMappingReadPlatformServiceImpl(mock(PlatformSecurityContext.class), jdbcTemplate,
                    queryFactory);
        }
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("insert into m_creditbureau (id, name, product, country, implementation_key) values (?, ?, ?, ?, ?)", BUREAU_ID,
                "Thunes", "Consumer", "Kenya", "42");
        jdbcTemplate.update("insert into m_organisation_creditbureau (id, alias, creditbureau_id, is_active) values (?, ?, ?, ?)",
                ORG_BUREAU_ID, "THU-Alias", BUREAU_ID, true);
        insertLoanProduct(FIRST_LOAN_PRODUCT_ID, "Short Term Loan", "STL1");
        insertLoanProduct(SECOND_LOAN_PRODUCT_ID, "Business Loan", "BSL2");

        // inserted out of id order, so the order of the result comes from the query
        insertMapping(SECOND_MAPPING_ID, ORG_BUREAU_ID, SECOND_LOAN_PRODUCT_ID, false, true, 15, false);
        insertMapping(FIRST_MAPPING_ID, ORG_BUREAU_ID, FIRST_LOAN_PRODUCT_ID, true, false, 30, true);
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_creditbureau_loanproduct_mapping where id between ? and ?", FIRST_MAPPING_ID, SECOND_MAPPING_ID);
        jdbcTemplate.update("delete from m_product_loan where id between ? and ?", FIRST_LOAN_PRODUCT_ID, SECOND_LOAN_PRODUCT_ID);
        jdbcTemplate.update("delete from m_organisation_creditbureau where id = ?", ORG_BUREAU_ID);
        jdbcTemplate.update("delete from m_creditbureau where id = ?", BUREAU_ID);
    }

    @Test
    void returnsWhatTheNativeQueryReturns() {
        assertEquals(jdbcTemplate.query(NATIVE_SQL, NATIVE_MAPPER),
                List.copyOf(creditBureauLoanProductMappingReadPlatformService.readCreditBureauLoanProductMapping()));
    }

    @Test
    void ordersTheMappingsById() {
        final List<Long> ids = creditBureauLoanProductMappingReadPlatformService.readCreditBureauLoanProductMapping().stream()
                .map(CreditBureauLoanProductMappingData::getCreditbureauLoanProductMappingId).toList();

        assertEquals(ids.stream().sorted().toList(), ids);
        assertEquals(List.of(FIRST_MAPPING_ID, SECOND_MAPPING_ID), ids.stream().filter(id -> id >= FIRST_MAPPING_ID).toList());
    }

    @Test
    void mapsEveryColumnOfTheMapping() {
        final CreditBureauLoanProductMappingData mapping = creditBureauLoanProductMappingReadPlatformService
                .readCreditBureauLoanProductMapping().stream()
                .filter(data -> data.getCreditbureauLoanProductMappingId() == FIRST_MAPPING_ID).findFirst().orElseThrow();

        assertEquals(ORG_BUREAU_ID, mapping.getOrganisationCreditBureauId());
        assertEquals("THU-Alias", mapping.getAlias());
        assertEquals("Consumer - Thunes - Kenya", mapping.getCreditbureauSummary());
        assertEquals("Short Term Loan", mapping.getLoanProductName());
        assertEquals(FIRST_LOAN_PRODUCT_ID, mapping.getLoanProductId());
        assertTrue(mapping.isCreditCheckMandatory());
        assertFalse(mapping.isSkipCrediCheckInFailure());
        assertEquals(30L, mapping.getStalePeriod());
        assertTrue(mapping.isActive());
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

    private void insertMapping(final long id, final long orgBureauId, final long loanProductId, final boolean isCreditCheckMandatory,
            final boolean skipCreditCheckInFailure, final int stalePeriod, final boolean isActive) {
        jdbcTemplate.update(
                "insert into m_creditbureau_loanproduct_mapping (id, organisation_creditbureau_id, loan_product_id, "
                        + "is_creditcheck_mandatory, skip_creditcheck_in_failure, stale_period, is_active) values (?, ?, ?, ?, ?, ?, ?)",
                id, orgBureauId, loanProductId, isCreditCheckMandatory, skipCreditCheckInFailure, stalePeriod, isActive);
    }
}
