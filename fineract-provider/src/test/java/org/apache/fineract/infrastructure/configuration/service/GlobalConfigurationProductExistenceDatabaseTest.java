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
package org.apache.fineract.infrastructure.configuration.service;

import static org.apache.fineract.query.QMClient.mClient;
import static org.apache.fineract.query.QMLoan.mLoan;
import static org.apache.fineract.query.QMSavingsAccount.mSavingsAccount;
import static org.apache.fineract.query.QMShareAccount.mShareAccount;
import static org.apache.fineract.query.QMShareProduct.mShareProduct;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.querydsl.sql.SQLBaseListener;
import com.querydsl.sql.SQLBindings;
import com.querydsl.sql.SQLListenerContext;
import com.querydsl.sql.SQLQueryFactory;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.fineract.infrastructure.configuration.api.GlobalConfigurationConstants;
import org.apache.fineract.infrastructure.configuration.data.GlobalConfigurationDataValidator;
import org.apache.fineract.infrastructure.configuration.domain.GlobalConfigurationProperty;
import org.apache.fineract.infrastructure.configuration.exception.GlobalConfigurationPropertyCannotBeModfied;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.test.querydsl.QuerydslDatabaseTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Import({ GlobalConfigurationPropertyUpdateService.class, GlobalConfigurationDataValidator.class, FromJsonHelper.class })
class GlobalConfigurationProductExistenceDatabaseTest extends QuerydslDatabaseTest {

    private static final long ACCOUNT_ID = 950_001L;
    private static final Date SUBMITTED_ON = Date.valueOf("2025-06-15");
    private static final Timestamp CREATED_ON = Timestamp.valueOf("2025-06-15 12:00:00");

    private final GlobalConfigurationPropertyUpdateService service;
    private final FromJsonHelper jsonHelper;
    private final SQLQueryFactory queryFactory;
    private final JdbcTemplate jdbcTemplate;
    private final PlatformTransactionManager transactionManager;

    @BeforeEach
    void verifyEmptyAccounts() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(queryFactory.select(mLoan.id).from(mLoan).fetchFirst()).isNull();
            assertThat(queryFactory.select(mSavingsAccount.id).from(mSavingsAccount).fetchFirst()).isNull();
            assertThat(queryFactory.select(mShareAccount.id).from(mShareAccount).fetchFirst()).isNull();
        });
    }

    @Test
    @Transactional
    void allowsChangeAndThenReportsNoChangeWhenAllAccountTablesAreEmpty() {
        final GlobalConfigurationProperty property = trapDoor();
        assertChangeAllowed(property);
        assertThat(service.update(property, changeValue())).isEmpty();
    }

    @Test
    @Transactional
    void locksForOneOrMorePendingLoans() {
        insertLoan(ACCOUNT_ID);
        assertLocked(trapDoor(), changeValue());
        insertLoan(ACCOUNT_ID + 1);
        assertLocked(trapDoor(), changeValue());
    }

    @Test
    @Transactional
    void locksEvenAnUnchangedValueForSavingsAlone() {
        insertSavingsAccount();
        assertLocked(trapDoor(), command("{\"value\":3,\"locale\":\"en\"}"));
    }

    @Test
    @Transactional
    void locksWithShareAndSavingsAccountsWithOrWithoutALoan() {
        insertSavingsAccount();
        insertShareAccount();
        assertLocked(trapDoor(), changeValue());
        insertLoan(ACCOUNT_ID);
        assertLocked(trapDoor(), changeValue());
    }

    @Test
    @Transactional
    void allowsOrdinaryConfigurationChangesWithExistingAccounts() {
        insertLoan(ACCOUNT_ID);
        assertChangeAllowed(trapDoor().setTrapDoor(false));
    }

    @Test
    @Transactional
    void checksTrapDoorBeforeValidatingAllowedValues() {
        final GlobalConfigurationProperty property = trapDoor().setName(GlobalConfigurationConstants.WCL_CHARGE_ACCRUAL_TIME)
                .setStringValue("eod");
        final JsonCommand invalid = command("{\"stringValue\":\"hourly\"}");
        assertThrows(PlatformApiDataValidationException.class, () -> service.update(property, invalid));
        assertThat(property.getStringValue()).isEqualTo("eod");

        insertLoan(ACCOUNT_ID);
        assertLocked(property, invalid);
        assertThat(property.getStringValue()).isEqualTo("eod");
    }

    @Test
    void seesPendingAndCommittedLoansButIgnoresRolledBackLoans() {
        final TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            insertLoan(ACCOUNT_ID);
            assertLocked(trapDoor(), changeValue());
            status.setRollbackOnly();
        });
        transaction.executeWithoutResult(status -> assertChangeAllowed(trapDoor()));

        transaction.executeWithoutResult(status -> insertLoan(ACCOUNT_ID));
        try {
            transaction.executeWithoutResult(status -> assertLocked(trapDoor(), changeValue()));
        } finally {
            transaction.executeWithoutResult(status -> deleteLoan());
        }
    }

    @Test
    @Transactional
    void executesOneUnboundScalarQueryOnlyForTrapDoors() {
        insertLoan(ACCOUNT_ID);
        final SQLBindings statement = captureProductCheck();
        assertThat(statement.getNullFriendlyBindings()).isEmpty();
        final String sql = statement.getSQL();
        final String normalized = sql.toLowerCase(Locale.ROOT).replace("\"", "").replace("`", "").replaceAll("[()\\s]+", " ");
        assertThat(StringUtils.countMatches(normalized, " exists ")).isEqualTo(3);
        assertThat(normalized).contains("exists select 1 from m_loan ", "or exists select 1 from m_savings_account ",
                "or exists select 1 from m_share_account ", "as products_exist").doesNotContain(" where ", " having ", " join ");

        assertScalar(sql, true);
        deleteLoan();
        assertScalar(sql, false);
        insertSavingsAccount();
        assertScalar(sql, true);
        insertShareAccount();
        assertScalar(sql, true);
    }

    private SQLBindings captureProductCheck() {
        final List<SQLBindings> statements = new ArrayList<>();
        final SQLBaseListener listener = new SQLBaseListener() {

            @Override
            public void executed(final SQLListenerContext context) {
                statements.add(context.getSQLBindings());
            }
        };
        queryFactory.getConfiguration().addListener(listener);
        try {
            assertChangeAllowed(trapDoor().setTrapDoor(false));
            assertThat(statements).isEmpty();
            assertLocked(trapDoor(), changeValue());
        } finally {
            queryFactory.getConfiguration().getListeners().getListeners().remove(listener);
        }

        assertThat(statements).hasSize(1);
        return statements.getFirst();
    }

    private void assertScalar(final String sql, final boolean expected) {
        final Boolean result = jdbcTemplate.queryForObject(sql, (row, rowNumber) -> {
            assertThat(row.getMetaData().getColumnCount()).isOne();
            assertThat(row.getMetaData().getColumnLabel(1)).isEqualToIgnoringCase("products_exist");
            final boolean value = row.getBoolean(1);
            assertThat(row.wasNull()).isFalse();
            return value;
        });
        assertThat(result).isEqualTo(expected);
    }

    private void assertChangeAllowed(final GlobalConfigurationProperty property) {
        assertThat(service.update(property, changeValue())).isEqualTo(Map.of("value", 4L));
        assertThat(property.getValue()).isEqualTo(4L);
    }

    private void assertLocked(final GlobalConfigurationProperty property, final JsonCommand command) {
        final GlobalConfigurationPropertyCannotBeModfied failure = assertThrows(GlobalConfigurationPropertyCannotBeModfied.class,
                () -> service.update(property, command));
        assertThat(failure.getGlobalisationMessageCode()).isEqualTo("error.msg.configuration.id.not.modifiable");
        assertThat(failure.getDefaultUserMessageArgs()).containsExactly(property.getId());
        assertThat(property.getValue()).isEqualTo(3L);
    }

    private static GlobalConfigurationProperty trapDoor() {
        final GlobalConfigurationProperty property = new GlobalConfigurationProperty();
        property.setId(23L);
        return property.setName(GlobalConfigurationConstants.ROUNDING_MODE).setTrapDoor(true).setValue(3L);
    }

    private JsonCommand changeValue() {
        return command("{\"value\":4,\"locale\":\"en\"}");
    }

    private JsonCommand command(final String json) {
        return new JsonCommand(1L, jsonHelper.parse(json), jsonHelper);
    }

    private void insertLoan(final long id) {
        queryFactory.insert(mLoan).set(mLoan.id, id).set(mLoan.accountNo, "config-" + id).set(mLoan.loanStatusId, 100)
                .set(mLoan.loanTypeEnum, 1).set(mLoan.currencyCode, "USD").set(mLoan.currencyDigits, 2)
                .set(mLoan.principalAmountProposed, BigDecimal.TEN).set(mLoan.principalAmount, BigDecimal.TEN)
                .set(mLoan.approvedPrincipal, BigDecimal.TEN).set(mLoan.netDisbursalAmount, BigDecimal.TEN).set(mLoan.interestMethodEnum, 0)
                .set(mLoan.repayEvery, 1).set(mLoan.repaymentPeriodFrequencyEnum, 2).set(mLoan.numberOfRepayments, 1)
                .set(mLoan.amortizationMethodEnum, 1).set(mLoan.createdBy, 1L).set(mLoan.createdOnUtc, CREATED_ON)
                .set(mLoan.lastModifiedBy, 1L).set(mLoan.lastModifiedOnUtc, CREATED_ON).execute();
    }

    private void deleteLoan() {
        queryFactory.delete(mLoan).where(mLoan.id.eq(ACCOUNT_ID)).execute();
    }

    private void insertSavingsAccount() {
        queryFactory.insert(mSavingsAccount).set(mSavingsAccount.id, ACCOUNT_ID).set(mSavingsAccount.accountNo, "config-savings")
                .set(mSavingsAccount.currencyCode, "USD").set(mSavingsAccount.currencyDigits, 2)
                .set(mSavingsAccount.submittedonDate, SUBMITTED_ON).set(mSavingsAccount.nominalAnnualInterestRate, BigDecimal.ZERO)
                .set(mSavingsAccount.interestCompoundingPeriodEnum, 1).set(mSavingsAccount.interestCalculationTypeEnum, 1)
                .set(mSavingsAccount.interestCalculationDaysInYearTypeEnum, 365).set(mSavingsAccount.createdBy, 1L)
                .set(mSavingsAccount.createdOnUtc, CREATED_ON).set(mSavingsAccount.lastModifiedBy, 1L)
                .set(mSavingsAccount.lastModifiedOnUtc, CREATED_ON).execute();
    }

    private void insertShareAccount() {
        queryFactory.insert(mClient).set(mClient.id, ACCOUNT_ID).set(mClient.accountNo, "config-client").set(mClient.officeId, 1L)
                .set(mClient.displayName, "Share holder").set(mClient.statusEnum, 300).set(mClient.isStaff, false)
                .set(mClient.createdBy, 1L).set(mClient.createdOnUtc, CREATED_ON).set(mClient.lastModifiedBy, 1L)
                .set(mClient.lastModifiedOnUtc, CREATED_ON).execute();
        queryFactory.insert(mShareProduct).set(mShareProduct.id, ACCOUNT_ID).set(mShareProduct.name, "Configuration shares")
                .set(mShareProduct.shortName, "CFGS").set(mShareProduct.description, "Configuration shares")
                .set(mShareProduct.currencyCode, "USD").set(mShareProduct.currencyDigits, 2).set(mShareProduct.totalShares, 10L)
                .set(mShareProduct.nominalClientShares, 1L).set(mShareProduct.unitPrice, BigDecimal.ONE)
                .set(mShareProduct.capitalAmount, BigDecimal.TEN).set(mShareProduct.accountingType, 1).execute();
        queryFactory.insert(mShareAccount).set(mShareAccount.id, ACCOUNT_ID).set(mShareAccount.accountNo, "config-share")
                .set(mShareAccount.productId, ACCOUNT_ID).set(mShareAccount.clientId, ACCOUNT_ID)
                .set(mShareAccount.savingsAccountId, ACCOUNT_ID).set(mShareAccount.statusEnum, 100)
                .set(mShareAccount.submittedDate, SUBMITTED_ON).set(mShareAccount.currencyCode, "USD").set(mShareAccount.currencyDigits, 2)
                .execute();
    }
}
