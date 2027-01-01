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
package org.apache.fineract.portfolio.collateral.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.collateral.data.CollateralData;
import org.apache.fineract.portfolio.collateral.exception.CollateralNotFoundException;
import org.apache.fineract.portfolio.loanaccount.domain.LoanRepositoryWrapper;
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
@Import(CollateralReadPlatformServiceDatabaseTest.TestConfig.class)
class CollateralReadPlatformServiceDatabaseTest extends QuerydslDatabaseTest {

    private static final long LOAN_ID = 990_711L;
    private static final long OTHER_LOAN_ID = 990_712L;
    private static final long LOAN_WITHOUT_CURRENCY_ID = 990_713L;

    private static final long CODE_ID = 990_731L;
    private static final long TYPE_ID = 990_721L;

    private static final long FULL_COLLATERAL_ID = 990_701L;
    private static final long ZERO_VALUE_COLLATERAL_ID = 990_702L;
    private static final long OTHER_LOAN_COLLATERAL_ID = 990_703L;
    private static final long NO_CURRENCY_COLLATERAL_ID = 990_704L;

    private static final String CURRENCY_CODE = "XTS";
    private static final String MISSING_CURRENCY_CODE = "XXX";

    private final JdbcTemplate jdbcTemplate;
    private final CollateralReadPlatformService collateralReadPlatformService;

    // named TestConfig so the component scan of the shared TestConfiguration skips it and its mocks stay in this test
    @Configuration
    static class TestConfig {

        @Bean
        CollateralReadPlatformService collateralReadPlatformService(final SQLQueryFactory queryFactory) {
            return new CollateralReadPlatformServiceImpl(mock(PlatformSecurityContext.class), queryFactory,
                    mock(LoanRepositoryWrapper.class));
        }
    }

    @BeforeEach
    void setUp() {
        jdbcTemplate.update(
                "insert into m_organisation_currency (code, decimal_places, currency_multiplesof, name, display_symbol, "
                        + "internationalized_name_code) values (?, ?, ?, ?, ?, ?)",
                CURRENCY_CODE, 2, 10, "Test currency", "T$", "currency.XTS");

        jdbcTemplate.update("insert into m_code (id, code_name, is_system_defined) values (?, ?, ?)", CODE_ID, "CollateralTestType", false);
        jdbcTemplate.update("insert into m_code_value (id, code_id, code_value, order_position, is_active, is_mandatory) "
                + "values (?, ?, ?, ?, ?, ?)", TYPE_ID, CODE_ID, "Gold", 1, true, false);

        insertLoan(LOAN_ID, CURRENCY_CODE);
        insertLoan(OTHER_LOAN_ID, CURRENCY_CODE);
        insertLoan(LOAN_WITHOUT_CURRENCY_ID, MISSING_CURRENCY_CODE);

        // inserted out of id order so the ordering is really tested
        insertCollateral(ZERO_VALUE_COLLATERAL_ID, LOAN_ID, BigDecimal.ZERO, null);
        insertCollateral(FULL_COLLATERAL_ID, LOAN_ID, new BigDecimal("1500.25"), "Gold ring");
        insertCollateral(OTHER_LOAN_COLLATERAL_ID, OTHER_LOAN_ID, new BigDecimal("5"), "Other loan");
        insertCollateral(NO_CURRENCY_COLLATERAL_ID, LOAN_WITHOUT_CURRENCY_ID, new BigDecimal("5"), "No currency");
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from m_loan_collateral where id between ? and ?", FULL_COLLATERAL_ID, NO_CURRENCY_COLLATERAL_ID);
        jdbcTemplate.update("delete from m_loan where id between ? and ?", LOAN_ID, LOAN_WITHOUT_CURRENCY_ID);
        jdbcTemplate.update("delete from m_code_value where id = ?", TYPE_ID);
        jdbcTemplate.update("delete from m_code where id = ?", CODE_ID);
        jdbcTemplate.update("delete from m_organisation_currency where code = ?", CURRENCY_CODE);
    }

    @Test
    void returnsOnlyCollateralsOfTheGivenLoanOrderedById() {
        final List<CollateralData> collaterals = collateralReadPlatformService.retrieveCollaterals(LOAN_ID);

        assertEquals(List.of(FULL_COLLATERAL_ID, ZERO_VALUE_COLLATERAL_ID), collaterals.stream().map(CollateralData::getId).toList());
    }

    @Test
    void mapsEveryFieldOfTheCollateral() {
        final CollateralData collateral = collateralReadPlatformService.retrieveCollateral(LOAN_ID, FULL_COLLATERAL_ID);

        assertEquals(FULL_COLLATERAL_ID, collateral.getId());
        assertEquals("Gold ring", collateral.getDescription());

        assertEquals(TYPE_ID, collateral.getType().getId());
        assertEquals("Gold", collateral.getType().getName());

        assertEquals(0, new BigDecimal("1500.25").compareTo(collateral.getValue()));

        assertEquals(CURRENCY_CODE, collateral.getCurrency().getCode());
        assertEquals("Test currency", collateral.getCurrency().getName());
        assertEquals(2, collateral.getCurrency().getDecimalPlaces());
        assertEquals(10, collateral.getCurrency().getInMultiplesOf());
        assertEquals("T$", collateral.getCurrency().getDisplaySymbol());
        assertEquals("currency.XTS", collateral.getCurrency().getNameCode());
    }

    @Test
    void returnsNullForZeroValue() {
        final CollateralData collateral = collateralReadPlatformService.retrieveCollateral(LOAN_ID, ZERO_VALUE_COLLATERAL_ID);

        assertNull(collateral.getValue());
    }

    @Test
    void throwsNotFoundForMissingOrAnotherLoansCollateral() {
        assertThrows(CollateralNotFoundException.class, () -> collateralReadPlatformService.retrieveCollateral(LOAN_ID, 999_999L));

        assertThrows(CollateralNotFoundException.class,
                () -> collateralReadPlatformService.retrieveCollateral(LOAN_ID, OTHER_LOAN_COLLATERAL_ID));
    }

    @Test
    void leavesOutCollateralsWhoseCurrencyIsNotInTheOrganisation() {
        assertEquals(List.of(), collateralReadPlatformService.retrieveCollaterals(LOAN_WITHOUT_CURRENCY_ID));

        assertThrows(CollateralNotFoundException.class,
                () -> collateralReadPlatformService.retrieveCollateral(LOAN_WITHOUT_CURRENCY_ID, NO_CURRENCY_COLLATERAL_ID));
    }

    private void insertLoan(final long id, final String currencyCode) {
        jdbcTemplate.update(
                "insert into m_loan (id, account_no, loan_status_id, loan_type_enum, currency_code, currency_digits, "
                        + "principal_amount_proposed, principal_amount, approved_principal, net_disbursal_amount, interest_method_enum, "
                        + "repay_every, repayment_period_frequency_enum, number_of_repayments, amortization_method_enum, "
                        + "created_by, created_on_utc, last_modified_by, last_modified_on_utc) "
                        + "values (?, ?, 100, 1, ?, 2, 1000, 1000, 1000, 1000, 0, 1, 2, 12, 1, 1, current_timestamp, 1, current_timestamp)",
                id, "COL" + id, currencyCode);
    }

    private void insertCollateral(final long id, final long loanId, final BigDecimal value, final String description) {
        jdbcTemplate.update("insert into m_loan_collateral (id, loan_id, type_cv_id, value, description) values (?, ?, ?, ?, ?)", id,
                loanId, TYPE_ID, value, description);
    }
}
