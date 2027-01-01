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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.querydsl.sql.SQLQueryFactory;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.service.PaginationHelper;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.data.CurrencyData;
import org.apache.fineract.portfolio.charge.domain.ChargeCalculationType;
import org.apache.fineract.portfolio.charge.domain.ChargeTimeType;
import org.apache.fineract.portfolio.charge.service.ChargeEnumerations;
import org.apache.fineract.portfolio.client.data.ClientChargeData;
import org.apache.fineract.portfolio.client.exception.ClientChargeNotFoundException;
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

/**
 * Runs {@link ClientChargeReadPlatformService#retrieveClientCharge(Long, Long)} through the Spring proxy against a real
 * database, so it fails here, as in production, if the method does not open a transaction for the query.
 */
@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import(ClientChargeByIdDatabaseTest.TestConfig.class)
class ClientChargeByIdDatabaseTest extends QuerydslDatabaseTest {

    private static final long HEAD_OFFICE = 1L;
    private static final long APP_USER = 1L;
    private static final long CLIENT = 991_801L;
    private static final long OTHER_CLIENT = 991_802L;
    private static final long CHARGE = 991_811L;
    private static final long FULL_CLIENT_CHARGE = 991_821L;
    private static final long MINIMAL_CLIENT_CHARGE = 991_822L;
    private static final long CURRENCY = 991_831L;
    private static final String CURRENCY_CODE = "QDT";

    private final JdbcTemplate jdbcTemplate;
    private final ClientChargeReadPlatformService service;

    // named TestConfig so the component scan of the shared TestConfiguration skips it
    @Configuration
    static class TestConfig {

        @Bean
        ClientChargeReadPlatformService clientChargeReadPlatformService(final JdbcTemplate jdbcTemplate,
                final SQLQueryFactory queryFactory) {
            return new ClientChargeReadPlatformServiceImpl(mock(PaginationHelper.class), jdbcTemplate,
                    mock(DatabaseSpecificSQLGenerator.class), mock(PlatformSecurityContext.class), queryFactory);
        }
    }

    @BeforeEach
    void insertFixtures() {
        jdbcTemplate.update(
                "insert into m_organisation_currency (id, code, decimal_places, currency_multiplesof, name, display_symbol, "
                        + "internationalized_name_code) values (?, ?, ?, ?, ?, ?, ?)",
                CURRENCY, CURRENCY_CODE, 2, 5, "Test currency", "T$", "currency.QDT");
        insertClient(CLIENT);
        insertClient(OTHER_CLIENT);
        // the amount, time, calculation and penalty differ from those of the client charges, which must win
        jdbcTemplate.update(
                "insert into m_charge (id, name, currency_code, charge_applies_to_enum, charge_time_enum, charge_calculation_enum, "
                        + "amount, is_penalty, is_active, is_deleted) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                CHARGE, "Test charge", CURRENCY_CODE, 3, ChargeTimeType.MONTHLY_FEE.getValue(),
                ChargeCalculationType.PERCENT_OF_AMOUNT.getValue(), 999, false, true, false);
        jdbcTemplate.update(
                "insert into m_client_charge (id, client_id, charge_id, is_penalty, charge_time_enum, charge_due_date, "
                        + "charge_calculation_enum, amount, amount_paid_derived, amount_waived_derived, amount_writtenoff_derived, "
                        + "amount_outstanding_derived, is_paid_derived, waived, is_active, inactivated_on_date) "
                        + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                FULL_CLIENT_CHARGE, CLIENT, CHARGE, true, ChargeTimeType.SPECIFIED_DUE_DATE.getValue(), LocalDate.of(2026, 3, 15),
                ChargeCalculationType.FLAT.getValue(), 100, 40, 30, 20, 10, true, true, true, LocalDate.of(2026, 4, 1));
        jdbcTemplate.update(
                "insert into m_client_charge (id, client_id, charge_id, is_penalty, charge_time_enum, charge_calculation_enum, amount, "
                        + "amount_outstanding_derived) values (?, ?, ?, ?, ?, ?, ?, ?)",
                MINIMAL_CLIENT_CHARGE, CLIENT, CHARGE, false, ChargeTimeType.SPECIFIED_DUE_DATE.getValue(),
                ChargeCalculationType.FLAT.getValue(), 50, 50);
    }

    @AfterEach
    void deleteFixtures() {
        jdbcTemplate.update("delete from m_client_charge where id in (?, ?)", FULL_CLIENT_CHARGE, MINIMAL_CLIENT_CHARGE);
        jdbcTemplate.update("delete from m_charge where id = ?", CHARGE);
        jdbcTemplate.update("delete from m_client where id in (?, ?)", CLIENT, OTHER_CLIENT);
        jdbcTemplate.update("delete from m_organisation_currency where id = ?", CURRENCY);
    }

    @Test
    void mapsEveryFieldOfTheClientCharge() {
        final ClientChargeData charge = service.retrieveClientCharge(CLIENT, FULL_CLIENT_CHARGE);

        assertThat(charge.getId()).isEqualTo(FULL_CLIENT_CHARGE);
        assertThat(charge.getClientId()).isEqualTo(CLIENT);
        assertThat(charge.getChargeId()).isEqualTo(CHARGE);
        assertThat(charge.getName()).isEqualTo("Test charge");
        assertThat(charge.getChargeTimeType()).isEqualTo(ChargeEnumerations.chargeTimeType(ChargeTimeType.SPECIFIED_DUE_DATE));
        assertThat(charge.getChargeCalculationType()).isEqualTo(ChargeEnumerations.chargeCalculationType(ChargeCalculationType.FLAT));
        assertThat(charge.getDueDate()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(charge.getInactivationDate()).isEqualTo(LocalDate.of(2026, 4, 1));
        assertThat(charge.getCurrency()).isEqualTo(new CurrencyData(CURRENCY_CODE, "Test currency", 2, 5, "T$", "currency.QDT"));
        assertThat(charge.getAmount()).isEqualByComparingTo("100");
        assertThat(charge.getAmountPaid()).isEqualByComparingTo("40");
        assertThat(charge.getAmountWaived()).isEqualByComparingTo("30");
        assertThat(charge.getAmountWrittenOff()).isEqualByComparingTo("20");
        assertThat(charge.getAmountOutstanding()).isEqualByComparingTo("10");
        assertThat(charge.isPenalty()).isTrue();
        assertThat(charge.getIsPaid()).isTrue();
        assertThat(charge.getIsWaived()).isTrue();
        assertThat(charge.getIsActive()).isTrue();
        assertThat(charge.getChargeOptions()).isNull();
    }

    // the old row mapper gave zero for a missing amount and false for a missing flag
    @Test
    void keepsTheDefaultsForMissingValues() {
        final ClientChargeData charge = service.retrieveClientCharge(CLIENT, MINIMAL_CLIENT_CHARGE);

        assertThat(charge.getAmountPaid()).isEqualByComparingTo("0");
        assertThat(charge.getAmountWaived()).isEqualByComparingTo("0");
        assertThat(charge.getAmountWrittenOff()).isEqualByComparingTo("0");
        assertThat(charge.isPenalty()).isFalse();
        assertThat(charge.getIsPaid()).isFalse();
        assertThat(charge.getIsWaived()).isFalse();
        assertThat(charge.getIsActive()).isFalse();
        assertThat(charge.getDueDate()).isNull();
        assertThat(charge.getInactivationDate()).isNull();
    }

    @Test
    void doesNotFindTheChargeOfAnotherClient() {
        assertThrows(ClientChargeNotFoundException.class, () -> service.retrieveClientCharge(OTHER_CLIENT, FULL_CLIENT_CHARGE));
    }

    @Test
    void doesNotFindAMissingCharge() {
        assertThrows(ClientChargeNotFoundException.class, () -> service.retrieveClientCharge(CLIENT, 991_899L));
    }

    private void insertClient(final long id) {
        jdbcTemplate.update(
                "insert into m_client (id, account_no, office_id, display_name, created_by, created_on_utc, last_modified_by, "
                        + "last_modified_on_utc) values (?, ?, ?, ?, ?, current_timestamp, ?, current_timestamp)",
                id, "CHG" + id, HEAD_OFFICE, "Test client " + id, APP_USER, APP_USER);
    }
}
